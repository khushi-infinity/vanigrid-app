"""Deterministic date/time extraction in Asia/Kolkata with ambiguity detection."""

from __future__ import annotations

import re
from dataclasses import dataclass
from datetime import datetime, timedelta, timezone
from zoneinfo import ZoneInfo

WEEKDAYS = {
    "monday": 0,
    "tuesday": 1,
    "wednesday": 2,
    "thursday": 3,
    "friday": 4,
    "saturday": 5,
    "sunday": 6,
    # Hindi transliteration & Devanagari cues
    "somvar": 0,
    "mangalvar": 1,
    "budhvar": 2,
    "guruvar": 3,
    "shukravar": 4,
    "shanivar": 5,
    "ravivar": 6,
    "सोमवार": 0,
    "मंगलवार": 1,
    "बुधवार": 2,
    "गुरुवार": 3,
    "शुक्रवार": 4,
    "शनिवार": 5,
    "रविवार": 6,
}

PERIOD_HOURS: dict[str, tuple[int, str]] = {
    "morning": (8, "morning"),
    "subah": (8, "morning"),
    "सुबह": (8, "morning"),
    "afternoon": (14, "afternoon"),
    "dopahar": (14, "afternoon"),
    "दोपहर": (14, "afternoon"),
    "evening": (18, "evening"),
    "shaam": (18, "evening"),
    "शाम": (18, "evening"),
    "night": (21, "night"),
    "tonight": (21, "tonight"),
    "raat": (21, "night"),
    "रात": (21, "night"),
}

TIME_REGEX = re.compile(
    r"\b(?:at\s+)?(\d{1,2})(?::(\d{2}))?\s*(a\.?m\.?|p\.?m\.?)\b", re.IGNORECASE
)
MILITARY_TIME_REGEX = re.compile(r"\bat\s+(\d{1,2}):(\d{2})\b", re.IGNORECASE)
IN_DURATION_REGEX = re.compile(
    r"\bin\s+(\d+)\s+(minute|minutes|min|hour|hours|hr|hrs)\b", re.IGNORECASE
)


@dataclass(frozen=True)
class ParsedDateTime:
    scheduled_at_utc: datetime | None
    local_dt: datetime | None
    human_label: str | None
    day_label: str | None
    has_explicit_day: bool
    has_explicit_time: bool
    needs_time_clarification: bool
    matched_spans: tuple[str, ...] = ()


def parse_schedule_expression(
    text: str,
    *,
    now: datetime | None = None,
    tz_name: str = "Asia/Kolkata",
) -> ParsedDateTime:
    """Parse natural relative dates, weekdays, periods, and clock times in IST."""
    tz = ZoneInfo(tz_name)
    reference = (now or datetime.now(timezone.utc)).astimezone(tz)
    lower = text.lower()
    matched_spans: list[str] = []

    # 1. Relative duration: "in 30 minutes", "in 2 hours"
    dur_match = IN_DURATION_REGEX.search(lower)
    if dur_match:
        amount = int(dur_match.group(1))
        unit = dur_match.group(2).lower()
        delta = timedelta(minutes=amount) if unit.startswith("min") else timedelta(hours=amount)
        target_local = (reference + delta).replace(second=0, microsecond=0)
        matched_spans.append(dur_match.group(0))
        return ParsedDateTime(
            scheduled_at_utc=target_local.astimezone(timezone.utc),
            local_dt=target_local,
            human_label=target_local.strftime("%I:%M %p").lstrip("0"),
            day_label="today" if target_local.date() == reference.date() else target_local.strftime("%A"),
            has_explicit_day=True,
            has_explicit_time=True,
            needs_time_clarification=False,
            matched_spans=tuple(matched_spans),
        )

    # 2. Detect day
    target_date = reference.date()
    day_label: str | None = None
    has_explicit_day = False

    if re.search(r"\bday after tomorrow\b", lower) or "परसों" in text or re.search(r"\bparso\b", lower):
        target_date = reference.date() + timedelta(days=2)
        day_label = "day after tomorrow"
        has_explicit_day = True
        matched_spans.extend(["day after tomorrow", "parso", "परसों"])
    elif re.search(r"\btomorrow\b", lower) or "कल" in text or re.search(r"\bkal\b", lower):
        target_date = reference.date() + timedelta(days=1)
        day_label = "tomorrow"
        has_explicit_day = True
        matched_spans.extend(["tomorrow", "kal", "कल"])
    elif re.search(r"\btoday\b", lower) or re.search(r"\btonight\b", lower) or "आज" in text or re.search(r"\baaj\b", lower):
        target_date = reference.date()
        day_label = "today"
        has_explicit_day = True
        matched_spans.extend(["today", "aaj", "आज"])
    else:
        for name, weekday_idx in WEEKDAYS.items():
            if re.search(rf"(?<!\w){re.escape(name)}(?!\w)", lower) or name in text:
                days_ahead = (weekday_idx - reference.weekday()) % 7
                if days_ahead == 0:
                    days_ahead = 7
                target_date = reference.date() + timedelta(days=days_ahead)
                day_label = target_date.strftime("%A")
                has_explicit_day = True
                matched_spans.extend([f"on {name}", f"next {name}", name])
                break

    # 3. Detect explicit clock time
    hour: int | None = None
    minute: int = 0
    period_label: str | None = None
    has_explicit_time = False

    time_match = TIME_REGEX.search(lower)
    mil_match = MILITARY_TIME_REGEX.search(lower) if not time_match else None
    if time_match:
        raw_hour = int(time_match.group(1))
        minute = int(time_match.group(2) or 0)
        meridiem = time_match.group(3).replace(".", "").lower()
        if 1 <= raw_hour <= 12 and 0 <= minute <= 59:
            hour = raw_hour % 12
            if meridiem == "pm":
                hour += 12
            has_explicit_time = True
            matched_spans.append(time_match.group(0))
    elif mil_match:
        raw_hour = int(mil_match.group(1))
        minute = int(mil_match.group(2))
        if 0 <= raw_hour <= 23 and 0 <= minute <= 59:
            hour = raw_hour
            has_explicit_time = True
            matched_spans.append(mil_match.group(0))

    # 4. Detect period of day (morning / afternoon / evening / night)
    for token, (default_hour, canonical) in PERIOD_HOURS.items():
        if re.search(rf"(?<!\w){re.escape(token)}(?!\w)", lower) or token in text:
            period_label = canonical
            if hour is None:
                hour = default_hour
                minute = 0
                has_explicit_time = True
            matched_spans.extend([f"in the {token}", f"this {token}", token])
            break

    # 5. Ambiguity check: user named a weekday/day without specifying morning/evening/clock time
    if has_explicit_day and not has_explicit_time:
        return ParsedDateTime(
            scheduled_at_utc=None,
            local_dt=None,
            human_label=None,
            day_label=day_label,
            has_explicit_day=True,
            has_explicit_time=False,
            needs_time_clarification=True,
            matched_spans=tuple(matched_spans),
        )

    if not has_explicit_day and not has_explicit_time:
        return ParsedDateTime(
            scheduled_at_utc=None,
            local_dt=None,
            human_label=None,
            day_label=None,
            has_explicit_day=False,
            has_explicit_time=False,
            needs_time_clarification=False,
            matched_spans=(),
        )

    assert hour is not None
    local_dt = datetime(
        target_date.year,
        target_date.month,
        target_date.day,
        hour,
        minute,
        0,
        tzinfo=tz,
    )
    # If only a clock time was given and it already passed today, move to tomorrow
    if not has_explicit_day and local_dt <= reference:
        local_dt = local_dt + timedelta(days=1)
        day_label = "tomorrow"
    elif day_label is None:
        day_label = "today"

    clock_str = local_dt.strftime("%I:%M %p").lstrip("0")
    if period_label and not (time_match or mil_match):
        if period_label == "tonight":
            human_label = "tonight"
        else:
            human_label = f"{day_label} {period_label}"
    else:
        human_label = f"{day_label} at {clock_str}"

    return ParsedDateTime(
        scheduled_at_utc=local_dt.astimezone(timezone.utc),
        local_dt=local_dt,
        human_label=human_label,
        day_label=day_label,
        has_explicit_day=has_explicit_day,
        has_explicit_time=True,
        needs_time_clarification=False,
        matched_spans=tuple(matched_spans),
    )


def extract_query_day(
    text: str,
    *,
    now: datetime | None = None,
    tz_name: str = "Asia/Kolkata",
) -> tuple[datetime | None, str]:
    """Extract target date filter for LIST_REMINDERS queries (e.g., 'tomorrow', 'today', 'Sunday')."""
    tz = ZoneInfo(tz_name)
    reference = (now or datetime.now(timezone.utc)).astimezone(tz)
    lower = text.lower()

    if re.search(r"\bday after tomorrow\b", lower) or "परसों" in text:
        return reference + timedelta(days=2), " for the day after tomorrow"
    if re.search(r"\btomorrow\b", lower) or "कल" in text or re.search(r"\bkal\b", lower):
        return reference + timedelta(days=1), " for tomorrow"
    if re.search(r"\btoday\b", lower) or "आज" in text or re.search(r"\baaj\b", lower):
        return reference, " for today"

    for name, weekday_idx in WEEKDAYS.items():
        if re.search(rf"(?<!\w){re.escape(name)}(?!\w)", lower) or name in text:
            days_ahead = (weekday_idx - reference.weekday()) % 7
            if days_ahead == 0:
                days_ahead = 7
            target = reference + timedelta(days=days_ahead)
            return target, f" for {target.strftime('%A')}"

    return None, ""
