"""Automated test suite for VaniGrid FastAPI backend (zero external credentials)."""

from __future__ import annotations

from datetime import datetime
from pathlib import Path
from zoneinfo import ZoneInfo

import pytest
from fastapi.testclient import TestClient

from app.core.config import get_settings
from app.core.languages import normalize_language
from app.database.session import configure_database, get_engine, init_db
from app.main import create_app
from app.schemas.contracts import IntentType
from app.services.intent.datetime_parser import parse_schedule_expression
from app.services.intent.engine import classify_intent


@pytest.fixture()
def isolated_client(tmp_path: Path, monkeypatch: pytest.MonkeyPatch):
    db_file = tmp_path / "vanigrid_test.db"
    monkeypatch.setenv("DATABASE_URL", f"sqlite:///{db_file}")
    monkeypatch.setenv("APP_ENV", "development")
    get_settings.cache_clear()
    configure_database(f"sqlite:///{db_file}")
    init_db()

    app = create_app()
    with TestClient(app) as client:
        yield client, db_file

    get_engine().dispose()
    get_settings.cache_clear()


def test_health_starts_without_credentials_and_reports_android_speech_pipeline(isolated_client):
    client, _ = isolated_client
    resp = client.get("/health")
    assert resp.status_code == 200
    body = resp.json()
    assert body["status"] == "ok"
    assert body["database_connected"] is True

    pipeline = body["speech_pipeline"]
    assert pipeline["provider"] == "android_speech_recognizer"
    assert pipeline["execution_location"] == "watch_client"
    assert pipeline["requires_backend_credentials"] is False
    assert len(pipeline["configured_languages"]) == 6
    assert "wispr" not in str(body).lower()


def test_assistant_rejects_empty_and_whitespace_transcripts(isolated_client):
    client, _ = isolated_client
    empty_resp = client.post(
        "/api/v1/assistant/process",
        json={"message": "", "language": "en-IN"},
    )
    assert empty_resp.status_code == 422

    blank_resp = client.post(
        "/api/v1/assistant/process",
        json={"message": "    ", "language": "en-IN"},
    )
    assert blank_resp.status_code == 422


def test_unsupported_language_normalizes_gracefully_and_preserves_6_indian_languages():
    assert normalize_language("hi-IN").bcp47 == "hi-IN"
    assert normalize_language("kn-IN").bcp47 == "kn-IN"
    assert normalize_language("ta-IN").bcp47 == "ta-IN"
    assert normalize_language("te-IN").bcp47 == "te-IN"
    assert normalize_language("ml-IN").bcp47 == "ml-IN"
    assert normalize_language("fr-FR").bcp47 == "en-IN"
    assert normalize_language(None).bcp47 == "en-IN"


def test_intent_classification_and_ist_date_parsing():
    assert classify_intent("Remind me to call my granddaughter tomorrow morning.").intent == IntentType.CREATE_REMINDER
    assert classify_intent("What do I need to do tomorrow?").intent == IntentType.LIST_REMINDERS
    assert classify_intent("Remember that I promised Ravi I would visit him on Sunday.").intent == IntentType.SAVE_MEMORY
    assert classify_intent("What did I promise Ravi?").intent == IntentType.SEARCH_MEMORY
    assert classify_intent("Mark my morning walk as completed.").intent == IntentType.COMPLETE_REMINDER
    assert classify_intent("Delete my evening medicine reminder.").intent == IntentType.DELETE_REMINDER
    assert classify_intent("What can you do?").intent == IntentType.GENERAL_HELP
    assert classify_intent("Blue elephants dancing on Mars").intent == IntentType.UNKNOWN

    ist = ZoneInfo("Asia/Kolkata")
    ref = datetime(2026, 11, 30, 10, 0, tzinfo=ist)
    parsed = parse_schedule_expression(
        "Remind me to call my granddaughter tomorrow morning", now=ref
    )
    assert parsed.needs_time_clarification is False
    assert parsed.local_dt is not None
    assert parsed.local_dt.day == 1
    assert parsed.local_dt.month == 12
    assert parsed.local_dt.hour == 8

    ambiguous = parse_schedule_expression("Remind me to visit Ravi on Sunday", now=ref)
    assert ambiguous.needs_time_clarification is True
    assert ambiguous.day_label == "Sunday"
    assert ambiguous.scheduled_at_utc is None


def test_end_to_end_assistant_reminders_memories_and_persistence(isolated_client):
    client, db_file = isolated_client

    # 1. Create reminder via recognized speech transcript
    r1 = client.post(
        "/api/v1/assistant/process",
        json={
            "message": "Remind me to call my granddaughter tomorrow morning.",
            "language": "en-IN",
        },
    )
    assert r1.status_code == 200
    b1 = r1.json()
    assert b1["success"] is True
    assert b1["intent"] == "CREATE_REMINDER"
    assert "call my granddaughter" in b1["response"].lower()
    reminder_id = b1["data"]["id"]
    assert b1["data"]["status"] == "PENDING"

    # 2. Retrieve tomorrow's reminders via recognized speech
    r2 = client.post(
        "/api/v1/assistant/process",
        json={"message": "What do I need to do tomorrow?", "language": "en-IN"},
    )
    assert r2.status_code == 200
    b2 = r2.json()
    assert b2["intent"] == "LIST_REMINDERS"
    assert len(b2["data"]) == 1
    assert b2["data"][0]["id"] == reminder_id

    # 3. Ambiguous reminder asks for clarification instead of inventing a time
    r_ambig = client.post(
        "/api/v1/assistant/process",
        json={"message": "Remind me to visit the temple on Sunday", "language": "en-IN"},
    )
    assert r_ambig.status_code == 200
    assert r_ambig.json()["needs_clarification"] is True
    assert "Sunday morning or Sunday evening" in r_ambig.json()["response"]

    # 4. Create & complete a reminder via voice
    client.post(
        "/api/v1/reminders",
        json={"title": "Morning walk", "language": "en-IN"},
    )
    r_comp = client.post(
        "/api/v1/assistant/process",
        json={"message": "Mark my morning walk as completed.", "language": "en-IN"},
    )
    assert r_comp.status_code == 200
    assert r_comp.json()["success"] is True
    assert r_comp.json()["data"]["status"] == "COMPLETED"

    # Completing non-existent reminder returns success=False honestly
    r_missing = client.post(
        "/api/v1/assistant/process",
        json={"message": "Mark my piano lesson as completed.", "language": "en-IN"},
    )
    assert r_missing.status_code == 200
    assert r_missing.json()["success"] is False

    # 5. Save and search personal memory
    r_mem = client.post(
        "/api/v1/assistant/process",
        json={
            "message": "Remember that I promised Ravi I would visit him on Sunday.",
            "language": "en-IN",
        },
    )
    assert r_mem.status_code == 200
    assert r_mem.json()["intent"] == "SAVE_MEMORY"
    memory_id = r_mem.json()["data"]["id"]

    r_search = client.post(
        "/api/v1/assistant/process",
        json={"message": "What did I promise Ravi?", "language": "en-IN"},
    )
    assert r_search.status_code == 200
    assert r_search.json()["intent"] == "SEARCH_MEMORY"
    assert any(m["id"] == memory_id for m in r_search.json()["data"])
    assert "Ravi" in r_search.json()["response"]

    # 6. Multilingual Hindi response check
    r_hi = client.post(
        "/api/v1/assistant/process",
        json={"message": "What can you do?", "language": "hi-IN"},
    )
    assert r_hi.status_code == 200
    assert r_hi.json()["language"] == "hi-IN"
    assert "रिमाइंडर" in r_hi.json()["response"]

    # 7. Simulate restart: dispose engine, recreate app pointing at same SQLite file
    get_engine().dispose()
    configure_database(f"sqlite:///{db_file}")
    init_db()
    with TestClient(create_app()) as restarted_client:
        rem_list = restarted_client.get("/api/v1/reminders").json()
        mem_list = restarted_client.get("/api/v1/memories").json()
        assert any(r["id"] == reminder_id for r in rem_list)
        assert any(m["id"] == memory_id for m in mem_list)

        # Delete memory & reminder cleanly, then verify 404 on repeat
        assert restarted_client.delete(f"/api/v1/memories/{memory_id}").status_code == 200
        assert restarted_client.delete(f"/api/v1/memories/{memory_id}").status_code == 404
        assert restarted_client.delete(f"/api/v1/reminders/{reminder_id}").status_code == 200
        assert restarted_client.delete(f"/api/v1/reminders/{reminder_id}").status_code == 404
