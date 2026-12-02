"""Stone 3.0 Conversation Summarization Engine.

Section 30:
Compresses older conversation history into structured conversation summaries
tracking key decisions, open tasks, and active entities while keeping recent messages intact.
"""

from __future__ import annotations
import re
from datetime import datetime, timezone
from typing import List
from .models import ConversationMessage, ConversationSummary
from .repository import MemoryRepository


class ConversationSummarizer:
    """Summarizes conversation transcripts into structured summary records."""

    def __init__(self, repository: MemoryRepository):
        self.repository = repository

    def summarize_conversation(
        self, conversation_id: str, user_id: str, messages: List[ConversationMessage]
    ) -> ConversationSummary:
        """Produce structured summary from messages."""
        if not messages:
            return ConversationSummary(
                conversation_id=conversation_id,
                user_id=user_id,
                summary="Empty conversation.",
                decisions=[],
                open_tasks=[],
                entities=[],
            )

        decisions = []
        open_tasks = []
        entities = set()
        key_points = []

        for msg in messages:
            content = msg.content
            # Entity detection: capitalize words
            capitalized = re.findall(r"\b[A-Z][a-zA-Z0-9_]{2,}\b", content)
            for cap in capitalized:
                if cap not in ("The", "This", "What", "When", "Where", "User", "Stone", "Tell"):
                    entities.add(cap)

            # Decisions
            if any(term in content.lower() for term in ["decided", "agreed", "set to", "chosen"]):
                decisions.append(content[:120])

            # Open tasks
            if any(term in content.lower() for term in ["todo", "task:", "need to", "implement"]):
                open_tasks.append(content[:120])

            if msg.role == "user":
                key_points.append(f"User: {content[:80]}")
            elif msg.role == "assistant":
                key_points.append(f"Stone: {content[:80]}")

        summary_text = "Conversation focus: " + "; ".join(key_points[-5:]) if key_points else "Ongoing conversation."

        summary_obj = ConversationSummary(
            conversation_id=conversation_id,
            user_id=user_id,
            summary=summary_text,
            decisions=decisions[-5:],
            open_tasks=open_tasks[-5:],
            entities=list(entities)[:15],
            updated_at=datetime.now(timezone.utc),
        )

        self.repository.save_summary(summary_obj)
        return summary_obj
