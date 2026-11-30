"""Database service for Reminder CRUD and search operations."""

from __future__ import annotations

from datetime import datetime, timedelta, timezone
from zoneinfo import ZoneInfo

from sqlalchemy import asc, desc, select
from sqlalchemy.orm import Session

from app.models.entities import Reminder
from app.schemas.contracts import ReminderCreate, ReminderStatus, ReminderUpdate


def create_reminder(db: Session, payload: ReminderCreate) -> Reminder:
    reminder = Reminder(
        title=payload.title.strip(),
        description=payload.description.strip() if payload.description else None,
        scheduled_at=payload.scheduled_at,
        timezone=payload.timezone or "Asia/Kolkata",
        original_utterance=payload.original_utterance.strip(),
        language=payload.language,
        status=ReminderStatus.PENDING.value,
    )
    db.add(reminder)
    db.commit()
    db.refresh(reminder)
    return reminder


def list_reminders(
    db: Session,
    *,
    status: str | None = None,
    day_start: datetime | None = None,
    day_end: datetime | None = None,
) -> list[Reminder]:
    stmt = select(Reminder)
    if status:
        stmt = stmt.where(Reminder.status == status)
    if day_start is not None:
        stmt = stmt.where(Reminder.scheduled_at >= day_start)
    if day_end is not None:
        stmt = stmt.where(Reminder.scheduled_at < day_end)
    stmt = stmt.order_by(asc(Reminder.scheduled_at).nullslast(), desc(Reminder.created_at))
    return list(db.scalars(stmt).all())


def get_reminder(db: Session, reminder_id: str) -> Reminder | None:
    return db.get(Reminder, reminder_id)


def update_reminder(
    db: Session, reminder_id: str, payload: ReminderUpdate
) -> Reminder | None:
    reminder = db.get(Reminder, reminder_id)
    if reminder is None:
        return None
    if payload.title is not None:
        reminder.title = payload.title.strip()
    if payload.description is not None:
        reminder.description = payload.description.strip()
    if payload.scheduled_at is not None:
        reminder.scheduled_at = payload.scheduled_at
    if payload.status is not None:
        reminder.status = payload.status.value
        if payload.status == ReminderStatus.COMPLETED:
            reminder.completed_at = datetime.now(timezone.utc)
        else:
            reminder.completed_at = None
    reminder.updated_at = datetime.now(timezone.utc)
    db.add(reminder)
    db.commit()
    db.refresh(reminder)
    return reminder


def delete_reminder(db: Session, reminder_id: str) -> bool:
    reminder = db.get(Reminder, reminder_id)
    if reminder is None:
        return False
    db.delete(reminder)
    db.commit()
    return True


def find_matching_reminder(
    db: Session, query: str, *, pending_only: bool = True
) -> Reminder | None:
    """Find best matching reminder by token overlap without mutating unrelated rows."""
    cleaned = query.strip().lower()
    if not cleaned:
        return None

    stmt = select(Reminder)
    if pending_only:
        stmt = stmt.where(Reminder.status == ReminderStatus.PENDING.value)
    candidates = list(db.scalars(stmt.order_by(desc(Reminder.created_at))).all())
    if not candidates:
        return None

    # Exact or substring match first
    for reminder in candidates:
        haystack = f"{reminder.title} {reminder.description or ''}".lower()
        if cleaned in haystack or reminder.title.lower() in cleaned:
            return reminder

    # Token overlap fallback
    stop_words = {"my", "the", "a", "an", "to", "as", "for", "of", "on", "in", "reminder"}
    query_tokens = {
        tok for tok in cleaned.split() if len(tok) > 1 and tok not in stop_words
    }
    if not query_tokens:
        return None

    best_match: Reminder | None = None
    best_score = 0
    for reminder in candidates:
        title_tokens = {
            tok
            for tok in reminder.title.lower().replace("'", "").split()
            if len(tok) > 1 and tok not in stop_words
        }
        score = len(query_tokens & title_tokens)
        if score > best_score:
            best_score = score
            best_match = reminder

    return best_match if best_score > 0 else None


def get_day_window(target_date: datetime, tz_name: str = "Asia/Kolkata") -> tuple[datetime, datetime]:
    """Return UTC [start, end) boundaries for a local calendar day."""
    tz = ZoneInfo(tz_name)
    local_dt = target_date.astimezone(tz) if target_date.tzinfo else target_date.replace(tzinfo=tz)
    start_local = local_dt.replace(hour=0, minute=0, second=0, microsecond=0)
    end_local = start_local + timedelta(days=1)
    return start_local.astimezone(timezone.utc), end_local.astimezone(timezone.utc)
