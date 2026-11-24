"""Stone Research Core 1.1 - Memory Retriever.
Retrieves relevant memories based on:
- semantic / keyword overlap
- topic relevance
- recency
- entity relevance
- conversation continuity
Filters out unrelated memories to avoid context pollution.
"""

from typing import Any, Dict, List, Optional
from .memory_models import ResearchSessionRecord, ConversationMemorySummary
from .research_memory import ResearchSessionMemory
from .conversation_memory import ConversationMemory


class MemoryRetriever:
    """Intelligently retrieves targeted memories matching the current question."""

    def __init__(
        self,
        research_memory: ResearchSessionMemory,
        conversation_memory: ConversationMemory,
    ):
        self.research_memory = research_memory
        self.conversation_memory = conversation_memory

    def retrieve_relevant_context(
        self,
        question: str,
        conversation_id: str,
        active_entities: Optional[List[str]] = None,
        active_topic: Optional[str] = None,
    ) -> Dict[str, Any]:
        """Retrieves and scores context strictly relevant to the question."""
        conv_summary = self.conversation_memory.get_compact_context(conversation_id)
        tokens = set(question.lower().split())

        # Retrieve relevant research sessions
        relevant_sessions = []
        for res_id in conv_summary.get("active_research_sessions", []):
            session = self.research_memory.get_session(res_id)
            if not session:
                continue

            # Compute relevance score
            relevance_score = 0.0
            session_tokens = set(session.question.lower().split())
            overlap = len(tokens.intersection(session_tokens))
            relevance_score += overlap * 1.5

            # Entity overlap
            if active_entities:
                for ent in active_entities:
                    if ent.lower() in session.question.lower() or any(
                        ent.lower() in e.lower() for e in session.entities
                    ):
                        relevance_score += 3.0

            # Topic overlap
            if active_topic and (
                active_topic.lower() in session.question.lower()
                or any(active_topic.lower() in str(c).lower() for c in session.claims)
            ):
                relevance_score += 2.0

            if relevance_score > 1.0 or not relevant_sessions:
                relevant_sessions.append((relevance_score, session))

        # Sort by relevance
        relevant_sessions.sort(key=lambda x: x[0], reverse=True)
        top_sessions = [s.to_dict() for _, s in relevant_sessions[:2]]

        return {
            "conversation_summary": conv_summary.get("conversation_summary", ""),
            "recent_questions": conv_summary.get("recent_questions", []),
            "recent_answers": conv_summary.get("recent_answers", []),
            "active_entities": conv_summary.get("active_entities", []),
            "active_topics": conv_summary.get("active_topics", []),
            "relevant_research_sessions": top_sessions,
        }
