"""FastAPI route definitions for VaniGrid backend.

Speech-to-text recognition runs natively on the Wear OS watch via Android
SpeechRecognizer behind a modular SpeechTranscriptionProvider interface, so
this backend receives recognized transcripts directly over JSON without
requiring external speech API credentials or unnecessary audio uploads.
"""

from __future__ import annotations

from fastapi import APIRouter, Depends, HTTPException, Query, status
from sqlalchemy import text
from sqlalchemy.orm import Session

from app.core.config import Settings, get_settings
from app.core.languages import SUPPORTED_LANGUAGES
from app.database.session import get_db
from app.schemas.contracts import (
    AssistantProcessRequest,
    AssistantProcessResponse,
    DeleteResponse,
    HealthResponse,
    MemoryCreate,
    MemoryOut,
    ReminderCreate,
    ReminderOut,
    ReminderUpdate,
    SpeechPipelineStatus,
)
from app.services.intent.engine import process_assistant_message
from app.services.memories import service as memory_service
from app.services.reminders import service as reminder_service

router = APIRouter()


@router.get("/health", response_model=HealthResponse, tags=["Health"])
def health_check(
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
) -> HealthResponse:
    db_ok = False
    try:
        db.execute(text("SELECT 1"))
        db_ok = True
    except Exception:
        db_ok = False

    pipeline = SpeechPipelineStatus(
        provider="android_speech_recognizer",
        execution_location="watch_client",
        requires_backend_credentials=False,
        configured_languages=[
            {
                "bcp47": lang.bcp47,
                "iso639_1": lang.iso639_1,
                "english_name": lang.english_name,
                "native_name": lang.native_name,
            }
            for lang in SUPPORTED_LANGUAGES.values()
        ],
        notice=(
            "Speech recognition runs natively on the Wear OS client via Android SpeechRecognizer. "
            "No external speech API credentials are required by the backend."
        ),
    )

    return HealthResponse(
        status="ok" if db_ok else "degraded",
        service=settings.app_name,
        version=settings.app_version,
        environment=settings.app_env,
        database_connected=db_ok,
        speech_pipeline=pipeline,
    )


@router.post(
    "/api/v1/assistant/process",
    response_model=AssistantProcessResponse,
    tags=["Assistant"],
)
def process_assistant(
    payload: AssistantProcessRequest,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
) -> AssistantProcessResponse:
    return process_assistant_message(
        db,
        message=payload.message,
        language=payload.language,
        tz_name=settings.default_timezone,
    )


@router.get("/api/v1/reminders", response_model=list[ReminderOut], tags=["Reminders"])
def get_reminders(
    status_filter: str | None = Query(default=None, alias="status"),
    db: Session = Depends(get_db),
) -> list[ReminderOut]:
    items = reminder_service.list_reminders(db, status=status_filter)
    return [ReminderOut.model_validate(item) for item in items]


@router.post(
    "/api/v1/reminders",
    response_model=ReminderOut,
    status_code=status.HTTP_201_CREATED,
    tags=["Reminders"],
)
def create_reminder_endpoint(
    payload: ReminderCreate,
    db: Session = Depends(get_db),
) -> ReminderOut:
    created = reminder_service.create_reminder(db, payload)
    return ReminderOut.model_validate(created)


@router.patch(
    "/api/v1/reminders/{reminder_id}",
    response_model=ReminderOut,
    tags=["Reminders"],
)
def update_reminder_endpoint(
    reminder_id: str,
    payload: ReminderUpdate,
    db: Session = Depends(get_db),
) -> ReminderOut:
    updated = reminder_service.update_reminder(db, reminder_id, payload)
    if updated is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Reminder not found.",
        )
    return ReminderOut.model_validate(updated)


@router.delete(
    "/api/v1/reminders/{reminder_id}",
    response_model=DeleteResponse,
    tags=["Reminders"],
)
def delete_reminder_endpoint(
    reminder_id: str,
    db: Session = Depends(get_db),
) -> DeleteResponse:
    deleted = reminder_service.delete_reminder(db, reminder_id)
    if not deleted:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Reminder not found.",
        )
    return DeleteResponse(success=True, deleted_id=reminder_id)


@router.get("/api/v1/memories", response_model=list[MemoryOut], tags=["Memories"])
def get_memories(
    q: str | None = Query(default=None, max_length=200),
    db: Session = Depends(get_db),
) -> list[MemoryOut]:
    items = memory_service.list_memories(db, query=q)
    return [MemoryOut.model_validate(item) for item in items]


@router.post(
    "/api/v1/memories",
    response_model=MemoryOut,
    status_code=status.HTTP_201_CREATED,
    tags=["Memories"],
)
def create_memory_endpoint(
    payload: MemoryCreate,
    db: Session = Depends(get_db),
) -> MemoryOut:
    created = memory_service.create_memory(db, payload)
    return MemoryOut.model_validate(created)


@router.delete(
    "/api/v1/memories/{memory_id}",
    response_model=DeleteResponse,
    tags=["Memories"],
)
def delete_memory_endpoint(
    memory_id: str,
    db: Session = Depends(get_db),
) -> DeleteResponse:
    deleted = memory_service.delete_memory(db, memory_id)
    if not deleted:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Memory not found.",
        )
    return DeleteResponse(success=True, deleted_id=memory_id)
