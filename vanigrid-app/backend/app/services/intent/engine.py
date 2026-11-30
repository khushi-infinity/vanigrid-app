"""Modular deterministic intent engine and action orchestrator for VaniGrid."""

from __future__ import annotations

import re
from dataclasses import dataclass
from datetime import datetime
from zoneinfo import ZoneInfo

from sqlalchemy.orm import Session

from app.core.languages import get_template, normalize_language
from app.models.entities import Conversation
from app.schemas.contracts import (
    AssistantProcessResponse,
    IntentType,
    MemoryCreate,
    MemoryOut,
    ReminderCreate,
    ReminderOut,
    ReminderStatus,
    ReminderUpdate,
)
from app.services.intent.datetime_parser import (
    extract_query_day,
    parse_schedule_expression,
)
from app.services.memories import service as memory_service
from app.services.reminders import service as reminder_service


@dataclass(frozen=True)
class DetectedIntent:
    intent: IntentType
    extracted_text: str


# Reusable pattern groups (not hardcoded single sentences)
_COMPLETE_PATTERNS = (
    re.compile(r"\b(mark|set|check|tick)\b.*\b(complete|completed|done|finished)\b", re.I),
    re.compile(r"\b(i\s+(have\s+)?(finished|completed|done|did))\b", re.I),
    re.compile(r"\b(complete|finish)\s+(my\s+)?reminder\b", re.I),
    re.compile(r"(पूरा\s*हो\s*गया|कम्प्लीट|मार्क\s*कर)", re.I),
)

_DELETE_PATTERNS = (
    re.compile(r"\b(delete|remove|cancel|clear|drop)\b.*\b(reminder|task|alarm)\b", re.I),
    re.compile(r"\b(delete|remove|cancel)\s+(my\s+)?(?!memory|note)\w+", re.I),
    re.compile(r"(हटा\s*दो|डिलीट\s*कर|रद्द\s*कर)", re.I),
)

_LIST_REMINDER_PATTERNS = (
    re.compile(r"\bwhat\s+(do\s+i|have\s+i|is|are)\b.*\b(need\s+to\s+do|scheduled|planned|reminders?|tasks?|agenda|on\s+my\s+list)\b", re.I),
    re.compile(r"\b(show|list|read|tell|check|get)\b.*\b(my\s+)?(reminders?|tasks?|schedule|agenda)\b", re.I),
    re.compile(r"\bdo\s+i\s+have\s+any\s+(reminders?|tasks?|plans?)\b", re.I),
    re.compile(r"(क्या\s*करना\s*है|मेरे\s*रिमाइंडर|कल\s*का\s*काम)", re.I),
)

_CREATE_REMINDER_PATTERNS = (
    re.compile(r"\bremind\s+me\b", re.I),
    re.compile(r"\b(set|add|create|schedule|save)\s+(a\s+)?reminder\b", re.I),
    re.compile(r"\bdon'?t\s+let\s+me\s+forget\s+to\b", re.I),
    re.compile(r"(रिमाइंडर\s*(सेट|लगा|सेव)|याद\s*दिलाना|याद\s*दिला\s*देना)", re.I),
)

_SEARCH_MEMORY_PATTERNS = (
    re.compile(r"\bwhat\s+did\s+i\s+(promise|tell|say|note|save|remember)\b", re.I),
    re.compile(r"\b(do\s+you\s+remember|find\s+(my\s+)?note|search\s+(my\s+)?memor|what\s+do\s+you\s+know\s+about|check\s+my\s+notes?)\b", re.I),
    re.compile(r"\b(show|read|list)\s+(my\s+)?(memories|notes|commitments)\b", re.I),
    re.compile(r"(मैंने\s*क्या\s*वादा|क्या\s*याद\s*रखा|मेरा\s*नोट)", re.I),
)

_SAVE_MEMORY_PATTERNS = (
    re.compile(r"\bremember\s+that\b", re.I),
    re.compile(r"\b(save|store|keep|make)\s+(a\s+)?(note|memory|commitment)\b", re.I),
    re.compile(r"\bnote\s+(that|down)\b", re.I),
    re.compile(r"\bplease\s+remember\b", re.I),
    re.compile(r"(याद\s*रखना|नोट\s*कर\s*लो|सेव\s*कर\s*लो)", re.I),
)

_HELP_PATTERNS = (
    re.compile(r"\b(help|what\s+can\s+you\s+do|how\s+do\s+i\s+use|commands?)\b", re.I),
    re.compile(r"(मदद|क्या\s*कर\s*सकते\s*हो)", re.I),
)


def classify_intent(utterance: str) -> DetectedIntent:
    """Classify a natural utterance into one of the 8 supported VaniGrid intents."""
    text = utterance.strip()
    if not text:
        return DetectedIntent(IntentType.UNKNOWN, "")

    for pattern in _COMPLETE_PATTERNS:
        if pattern.search(text):
            return DetectedIntent(IntentType.COMPLETE_REMINDER, text)

    for pattern in _DELETE_PATTERNS:
        if pattern.search(text):
            return DetectedIntent(IntentType.DELETE_REMINDER, text)

    for pattern in _LIST_REMINDER_PATTERNS:
        if pattern.search(text):
            return DetectedIntent(IntentType.LIST_REMINDERS, text)

    for pattern in _CREATE_REMINDER_PATTERNS:
        if pattern.search(text):
            return DetectedIntent(IntentType.CREATE_REMINDER, text)

    for pattern in _SEARCH_MEMORY_PATTERNS:
        if pattern.search(text):
            return DetectedIntent(IntentType.SEARCH_MEMORY, text)

    for pattern in _SAVE_MEMORY_PATTERNS:
        if pattern.search(text):
            return DetectedIntent(IntentType.SAVE_MEMORY, text)

    for pattern in _HELP_PATTERNS:
        if pattern.search(text):
            return DetectedIntent(IntentType.GENERAL_HELP, text)

    return DetectedIntent(IntentType.UNKNOWN, text)


def _clean_reminder_title(utterance: str, time_spans: tuple[str, ...]) -> str:
    cleaned = utterance.strip().rstrip(".!?")
    prefixes = [
        r"^please\s+",
        r"^remind\s+me\s+to\s+",
        r"^remind\s+me\s+about\s+",
        r"^remind\s+me\s+",
        r"^(?:set|add|create|schedule|save)\s+(?:a\s+)?reminder\s+(?:to|for|about)\s+",
        r"^(?:set|add|create|schedule|save)\s+(?:a\s+)?reminder\s+",
        r"^don'?t\s+let\s+me\s+forget\s+to\s+",
        r"^मुझे\s+",
    ]
    for prefix in prefixes:
        cleaned = re.sub(prefix, "", cleaned, flags=re.I).strip()

    # Remove recognized schedule phrases from the end/middle while keeping action intact
    for span in sorted(time_spans, key=len, reverse=True):
        if span:
            cleaned = re.sub(rf"(?<!\w){re.escape(span)}(?!\w)", "", cleaned, flags=re.I)

    cleaned = re.sub(r"\b(?:on|at|for|in\s+the)\s*$", "", cleaned, flags=re.I)
    cleaned = re.sub(r"\s{2,}", " ", cleaned).strip(" ,.-")
    if not cleaned:
        return utterance.strip().rstrip(".!?")
    return cleaned[0].upper() + cleaned[1:]


def _extract_target_phrase(utterance: str, mode: str) -> str:
    text = utterance.strip().rstrip(".!?")
    if mode == "complete":
        text = re.sub(
            r"^(?:please\s+)?(?:mark|set|check|tick)\s+(?:my\s+)?", "", text, flags=re.I
        )
        text = re.sub(
            r"\s+(?:as\s+)?(?:complete|completed|done|finished)$", "", text, flags=re.I
        )
        text = re.sub(
            r"^(?:i\s+(?:have\s+)?)?(?:finished|completed|done|did)\s+(?:my\s+)?",
            "",
            text,
            flags=re.I,
        )
    elif mode == "delete":
        text = re.sub(
            r"^(?:please\s+)?(?:delete|remove|cancel|clear|drop)\s+(?:the\s+|my\s+)?(?:reminder\s+(?:to|for|about)?\s*)?",
            "",
            text,
            flags=re.I,
        )
    return text.strip(" ,.-")


def _extract_memory_content(utterance: str) -> tuple[str, str]:
    text = utterance.strip().rstrip(".!?")
    prefixes = [
        r"^(?:please\s+)?remember\s+that\s+",
        r"^(?:please\s+)?remember\s+",
        r"^(?:please\s+)?(?:save|store|keep|make)\s+(?:a\s+)?(?:note|memory|commitment)\s+(?:that\s+)?",
        r"^(?:please\s+)?note\s+(?:that|down)\s+",
        r"^याद\s*रखना\s*(?:कि\s*)?",
    ]
    for prefix in prefixes:
        text = re.sub(prefix, "", text, flags=re.I).strip()

    lower = text.lower()
    if any(w in lower for w in ("promise", "promised", "visit", "meet", "call", "वादा")):
        category = "commitment"
    elif any(w in lower for w in ("doctor", "medicine", "tablet", "pill", "clinic", "दवाई")):
        category = "health_note"
    elif any(w in lower for w in ("granddaughter", "grandson", "son", "daughter", "family", "wife", "husband")):
        category = "family"
    else:
        category = "personal_note"

    cleaned = text.strip(" ,.-") or utterance.strip()
    return cleaned[0].upper() + cleaned[1:], category


def _format_reminder_summary(reminder: ReminderOut, tz_name: str) -> str:
    if reminder.scheduled_at is None:
        return reminder.title
    tz = ZoneInfo(tz_name)
    local_dt = reminder.scheduled_at.astimezone(tz)
    time_label = local_dt.strftime("%I:%M %p").lstrip("0")
    return f"{reminder.title} at {time_label}"


def _log_conversation(
    db: Session,
    *,
    user_message: str,
    assistant_response: str,
    detected_intent: IntentType,
    language: str,
) -> None:
    record = Conversation(
        user_message=user_message,
        assistant_response=assistant_response,
        detected_intent=detected_intent.value,
        language=language,
    )
    db.add(record)
    db.commit()


def process_assistant_message(
    db: Session,
    *,
    message: str,
    language: str = "en-IN",
    tz_name: str = "Asia/Kolkata",
    now: datetime | None = None,
) -> AssistantProcessResponse:
    """Process a transcribed utterance, execute DB action, persist conversation, and return structured reply."""
    norm_lang = normalize_language(language).bcp47
    detected = classify_intent(message)
    intent = detected.intent

    if intent == IntentType.CREATE_REMINDER:
        parsed_dt = parse_schedule_expression(message, now=now, tz_name=tz_name)
        if parsed_dt.needs_time_clarification and parsed_dt.day_label:
            reply = get_template(norm_lang, "reminder_clarify_period").format(
                day_label=parsed_dt.day_label
            )
            _log_conversation(
                db,
                user_message=message,
                assistant_response=reply,
                detected_intent=intent,
                language=norm_lang,
            )
            return AssistantProcessResponse(
                success=True,
                intent=intent,
                response=reply,
                language=norm_lang,
                needs_clarification=True,
                data={
                    "pending_title": _clean_reminder_title(message, parsed_dt.matched_spans),
                    "day_label": parsed_dt.day_label,
                },
            )

        title = _clean_reminder_title(message, parsed_dt.matched_spans)
        created = reminder_service.create_reminder(
            db,
            ReminderCreate(
                title=title,
                description=None,
                scheduled_at=parsed_dt.scheduled_at_utc,
                timezone=tz_name,
                original_utterance=message,
                language=norm_lang,
            ),
        )
        out = ReminderOut.model_validate(created)
        if parsed_dt.human_label:
            reply = get_template(norm_lang, "reminder_saved").format(
                title=out.title.lower() if norm_lang == "en-IN" else out.title,
                when=parsed_dt.human_label,
            )
        else:
            reply = get_template(norm_lang, "reminder_saved_no_time").format(
                title=out.title.lower() if norm_lang == "en-IN" else out.title,
            )
        _log_conversation(
            db,
            user_message=message,
            assistant_response=reply,
            detected_intent=intent,
            language=norm_lang,
        )
        return AssistantProcessResponse(
            success=True,
            intent=intent,
            response=reply,
            language=norm_lang,
            data=out.model_dump(mode="json"),
        )

    if intent == IntentType.LIST_REMINDERS:
        target_day, scope_label = extract_query_day(message, now=now, tz_name=tz_name)
        day_start = day_end = None
        if target_day is not None:
            day_start, day_end = reminder_service.get_day_window(target_day, tz_name=tz_name)

        reminders = reminder_service.list_reminders(
            db,
            status=ReminderStatus.PENDING.value,
            day_start=day_start,
            day_end=day_end,
        )
        items_out = [ReminderOut.model_validate(r) for r in reminders]
        if not items_out:
            reply = get_template(norm_lang, "reminders_none").format(scope=scope_label)
        else:
            summaries = "; ".join(_format_reminder_summary(r, tz_name) for r in items_out)
            noun = "reminder" if len(items_out) == 1 else "reminders"
            reply = get_template(norm_lang, "reminders_list").format(
                count=len(items_out),
                noun=noun,
                scope=scope_label,
                items=summaries,
            )
        _log_conversation(
            db,
            user_message=message,
            assistant_response=reply,
            detected_intent=intent,
            language=norm_lang,
        )
        return AssistantProcessResponse(
            success=True,
            intent=intent,
            response=reply,
            language=norm_lang,
            data=[item.model_dump(mode="json") for item in items_out],
        )

    if intent == IntentType.COMPLETE_REMINDER:
        target_phrase = _extract_target_phrase(message, mode="complete")
        match = reminder_service.find_matching_reminder(
            db, target_phrase, pending_only=True
        )
        if match is None:
            reply = get_template(norm_lang, "reminder_not_found").format(
                query=target_phrase or message
            )
            _log_conversation(
                db,
                user_message=message,
                assistant_response=reply,
                detected_intent=intent,
                language=norm_lang,
            )
            return AssistantProcessResponse(
                success=False,
                intent=intent,
                response=reply,
                language=norm_lang,
                data=None,
            )

        updated = reminder_service.update_reminder(
            db, match.id, ReminderUpdate(status=ReminderStatus.COMPLETED)
        )
        assert updated is not None
        out = ReminderOut.model_validate(updated)
        reply = get_template(norm_lang, "reminder_completed").format(title=out.title)
        _log_conversation(
            db,
            user_message=message,
            assistant_response=reply,
            detected_intent=intent,
            language=norm_lang,
        )
        return AssistantProcessResponse(
            success=True,
            intent=intent,
            response=reply,
            language=norm_lang,
            data=out.model_dump(mode="json"),
        )

    if intent == IntentType.DELETE_REMINDER:
        target_phrase = _extract_target_phrase(message, mode="delete")
        match = reminder_service.find_matching_reminder(
            db, target_phrase, pending_only=False
        )
        if match is None:
            reply = get_template(norm_lang, "reminder_not_found").format(
                query=target_phrase or message
            )
            _log_conversation(
                db,
                user_message=message,
                assistant_response=reply,
                detected_intent=intent,
                language=norm_lang,
            )
            return AssistantProcessResponse(
                success=False,
                intent=intent,
                response=reply,
                language=norm_lang,
                data=None,
            )

        deleted_title = match.title
        deleted_id = match.id
        reminder_service.delete_reminder(db, deleted_id)
        reply = get_template(norm_lang, "reminder_deleted").format(title=deleted_title)
        _log_conversation(
            db,
            user_message=message,
            assistant_response=reply,
            detected_intent=intent,
            language=norm_lang,
        )
        return AssistantProcessResponse(
            success=True,
            intent=intent,
            response=reply,
            language=norm_lang,
            data={"deleted_id": deleted_id, "title": deleted_title},
        )

    if intent == IntentType.SAVE_MEMORY:
        content, category = _extract_memory_content(message)
        saved = memory_service.create_memory(
            db,
            MemoryCreate(
                content=content,
                category=category,
                original_utterance=message,
                language=norm_lang,
            ),
        )
        out = MemoryOut.model_validate(saved)
        reply = get_template(norm_lang, "memory_saved").format(content=out.content)
        _log_conversation(
            db,
            user_message=message,
            assistant_response=reply,
            detected_intent=intent,
            language=norm_lang,
        )
        return AssistantProcessResponse(
            success=True,
            intent=intent,
            response=reply,
            language=norm_lang,
            data=out.model_dump(mode="json"),
        )

    if intent == IntentType.SEARCH_MEMORY:
        matches = memory_service.list_memories(db, query=message)
        items_out = [MemoryOut.model_validate(m) for m in matches]
        if not items_out:
            reply = get_template(norm_lang, "memories_none").format(query=message)
        else:
            joined = "; ".join(item.content for item in items_out[:3])
            reply = get_template(norm_lang, "memories_found").format(items=joined)
        _log_conversation(
            db,
            user_message=message,
            assistant_response=reply,
            detected_intent=intent,
            language=norm_lang,
        )
        return AssistantProcessResponse(
            success=True,
            intent=intent,
            response=reply,
            language=norm_lang,
            data=[item.model_dump(mode="json") for item in items_out],
        )

    if intent == IntentType.GENERAL_HELP:
        reply = get_template(norm_lang, "help")
        _log_conversation(
            db,
            user_message=message,
            assistant_response=reply,
            detected_intent=intent,
            language=norm_lang,
        )
        return AssistantProcessResponse(
            success=True,
            intent=intent,
            response=reply,
            language=norm_lang,
            data=None,
        )

    reply = get_template(norm_lang, "unknown")
    _log_conversation(
        db,
        user_message=message,
        assistant_response=reply,
        detected_intent=IntentType.UNKNOWN,
        language=norm_lang,
    )
    return AssistantProcessResponse(
        success=True,
        intent=IntentType.UNKNOWN,
        response=reply,
        language=norm_lang,
        needs_clarification=True,
        data=None,
    )
