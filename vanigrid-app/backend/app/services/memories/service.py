"""Database service for Memory CRUD and keyword search."""

from __future__ import annotations

from sqlalchemy import desc, select
from sqlalchemy.orm import Session

from app.models.entities import Memory
from app.schemas.contracts import MemoryCreate


def create_memory(db: Session, payload: MemoryCreate) -> Memory:
    memory = Memory(
        content=payload.content.strip(),
        category=payload.category.strip() or "general",
        original_utterance=payload.original_utterance.strip(),
        language=payload.language,
    )
    db.add(memory)
    db.commit()
    db.refresh(memory)
    return memory


def list_memories(db: Session, *, query: str | None = None) -> list[Memory]:
    stmt = select(Memory).order_by(desc(Memory.created_at))
    all_memories = list(db.scalars(stmt).all())
    if not query or not query.strip():
        return all_memories

    cleaned = query.strip().lower()
    stop_words = {
        "what", "did", "i", "about", "my", "the", "a", "an", "to", "for",
        "of", "on", "in", "do", "does", "was", "is", "tell", "me", "remember",
        "promise", "promised", "note", "notes", "memory", "memories", "saved",
    }
    tokens = [
        tok.strip("?.!,;:\"'")
        for tok in cleaned.split()
        if tok.strip("?.!,;:\"'") and tok.strip("?.!,;:\"'") not in stop_words
    ]
    if not tokens:
        return all_memories

    scored: list[tuple[int, Memory]] = []
    for memory in all_memories:
        haystack = f"{memory.content} {memory.category} {memory.original_utterance}".lower()
        score = sum(1 for tok in tokens if tok in haystack)
        if score > 0:
            scored.append((score, memory))

    scored.sort(key=lambda item: item[0], reverse=True)
    return [item[1] for item in scored]


def delete_memory(db: Session, memory_id: str) -> bool:
    memory = db.get(Memory, memory_id)
    if memory is None:
        return False
    db.delete(memory)
    db.commit()
    return True
