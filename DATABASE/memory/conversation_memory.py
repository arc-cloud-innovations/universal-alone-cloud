"""Stone Research Core 1.1 - Conversation Memory.
Maintains a compact, rolling conversational representation per conversation:
- conversation summary
- active entities
- active topics
- recent questions and answers (bounded window)
- active research sessions
"""

from typing import Dict, List, Optional
from datetime import datetime, timezone
from .memory_models import ConversationMemorySummary, ConversationTurnRecord
from .memory_policy import MemoryPolicy


class ConversationMemory:
    """Stores compact conversational state without overloading LLM context."""

    def __init__(self, max_recent: int = 5):
        self.max_recent = max_recent
        self._summaries: Dict[str, ConversationMemorySummary] = {}
        self._turns: Dict[str, List[ConversationTurnRecord]] = {}

    def get_or_create(self, conversation_id: str) -> ConversationMemorySummary:
        if conversation_id not in self._summaries:
            self._summaries[conversation_id] = ConversationMemorySummary(
                conversation_id=conversation_id
            )
            self._turns[conversation_id] = []
        return self._summaries[conversation_id]

    def add_turn(
        self,
        conversation_id: str,
        role: str,
        content: str,
        turn_id: Optional[str] = None,
        research_id: Optional[str] = None,
        entities: Optional[List[str]] = None,
        topic: Optional[str] = None,
    ) -> ConversationMemorySummary:
        """Adds a turn, updates recent Q/A and rolls summary."""
        summary = self.get_or_create(conversation_id)
        clean_content = MemoryPolicy.redact_sensitive(content)

        turn = ConversationTurnRecord(
            turn_id=turn_id or f"turn_{len(self._turns[conversation_id])+1}",
            role=role,
            content=clean_content,
            research_id=research_id,
            entities_mentioned=entities or [],
            topic=topic,
        )
        self._turns[conversation_id].append(turn)

        # Enforce rolling window
        if len(self._turns[conversation_id]) > MemoryPolicy.MAX_CONVERSATION_TURNS_KEPT:
            self._turns[conversation_id] = self._turns[conversation_id][-MemoryPolicy.MAX_CONVERSATION_TURNS_KEPT:]

        # Update summary fields
        if role == "user":
            summary.recent_questions.append(clean_content)
            if len(summary.recent_questions) > self.max_recent:
                summary.recent_questions = summary.recent_questions[-self.max_recent:]
        else:
            summary.recent_answers.append(clean_content)
            if len(summary.recent_answers) > self.max_recent:
                summary.recent_answers = summary.recent_answers[-self.max_recent:]

        if research_id and research_id not in summary.active_research_sessions:
            summary.active_research_sessions.append(research_id)

        if entities:
            for ent in entities:
                if ent not in summary.active_entities:
                    summary.active_entities.append(ent)

        if topic and topic not in summary.active_topics:
            summary.active_topics.append(topic)

        # Quick summary update
        if len(summary.recent_questions) > 0:
            summary.conversation_summary = (
                f"Conversation focusing on {', '.join(summary.active_topics[:3]) or 'topics'} "
                f"with {len(self._turns[conversation_id])} turns."
            )
        summary.updated_at = datetime.now(timezone.utc).isoformat()
        return summary

    def get_compact_context(self, conversation_id: str) -> Dict:
        """Returns the dictionary representation conforming to Section 10."""
        summary = self.get_or_create(conversation_id)
        return summary.to_dict()

    def clear(self, conversation_id: str) -> bool:
        if conversation_id in self._summaries:
            del self._summaries[conversation_id]
            if conversation_id in self._turns:
                del self._turns[conversation_id]
            return True
        return False
