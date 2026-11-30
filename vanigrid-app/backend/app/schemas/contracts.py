"""Pydantic request and response contracts for VaniGrid API."""

from __future__ import annotations

from datetime import datetime
from enum import Enum
from typing import Any

from pydantic import BaseModel, ConfigDict, Field, field_validator


class ReminderStatus(str, Enum):
    PENDING = "PENDING"
    COMPLETED = "COMPLETED"


class IntentType(str, Enum):
    CREATE_REMINDER = "CREATE_REMINDER"
    LIST_REMINDERS = "LIST_REMINDERS"
    COMPLETE_REMINDER = "COMPLETE_REMINDER"
    DELETE_REMINDER = "DELETE_REMINDER"
    SAVE_MEMORY = "SAVE_MEMORY"
    SEARCH_MEMORY = "SEARCH_MEMORY"
    GENERAL_HELP = "GENERAL_HELP"
    UNKNOWN = "UNKNOWN"


class SpeechPipelineStatus(BaseModel):
    provider: str
    execution_location: str  # "watch_client"
    requires_backend_credentials: bool
    configured_languages: list[dict[str, str]]
    notice: str


class HealthResponse(BaseModel):
    status: str
    service: str
    version: str
    environment: str
    database_connected: bool
    speech_pipeline: SpeechPipelineStatus


class AssistantProcessRequest(BaseModel):
    message: str = Field(..., min_length=1, max_length=1500)
    language: str = Field(default="en-IN", max_length=16)

    @field_validator("message")
    @classmethod
    def message_must_not_be_blank(cls, value: str) -> str:
        cleaned = value.strip()
        if not cleaned:
            raise ValueError("Transcript message cannot be empty.")
        return cleaned


class AssistantProcessResponse(BaseModel):
    success: bool
    intent: IntentType
    response: str
    language: str
    needs_clarification: bool = False
    data: dict[str, Any] | list[dict[str, Any]] | None = None


class ReminderCreate(BaseModel):
    title: str = Field(..., min_length=1, max_length=200)
    description: str | None = Field(default=None, max_length=1000)
    scheduled_at: datetime | None = None
    timezone: str = Field(default="Asia/Kolkata", max_length=64)
    original_utterance: str = Field(default="", max_length=1500)
    language: str = Field(default="en-IN", max_length=16)


class ReminderUpdate(BaseModel):
    title: str | None = Field(default=None, min_length=1, max_length=200)
    description: str | None = Field(default=None, max_length=1000)
    scheduled_at: datetime | None = None
    status: ReminderStatus | None = None


class ReminderOut(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: str
    title: str
    description: str | None
    scheduled_at: datetime | None
    timezone: str
    original_utterance: str
    language: str
    status: str
    created_at: datetime
    updated_at: datetime
    completed_at: datetime | None


class MemoryCreate(BaseModel):
    content: str = Field(..., min_length=1, max_length=1500)
    category: str = Field(default="general", max_length=64)
    original_utterance: str = Field(default="", max_length=1500)
    language: str = Field(default="en-IN", max_length=16)


class MemoryOut(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: str
    content: str
    category: str
    original_utterance: str
    language: str
    created_at: datetime
    updated_at: datetime


class DeleteResponse(BaseModel):
    success: bool
    deleted_id: str
