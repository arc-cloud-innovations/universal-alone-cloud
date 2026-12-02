"""
ALONE Context Optimizer & Smart Context Budgeting.
Solves the 'RAG · 80 memories' pollution issue:
1. Skips RAG memory retrieval entirely on greetings, simple facts, corporate overviews, and device actions.
2. Limits conversational memory retrieval to top 3 snippets with similarity threshold >= 0.72.
3. Prunes dialogue history to the last 2-3 relevant turns matching the active topic.
4. Enforces strict token context budgets per execution path.
"""

import logging
from typing import Any, Dict, List, Optional, Tuple

logger = logging.getLogger("alone.performance.context_optimizer")

PATH_TOKEN_BUDGETS = {
    "DIRECT_FAST_PATH": {"max_prompt_tokens": 0, "max_completion_tokens": 64},
    "FAST_MISTRAL_PATH": {"max_prompt_tokens": 300, "max_completion_tokens": 128},
    "GENERAL_CONVERSATION_PATH": {"max_prompt_tokens": 600, "max_completion_tokens": 256},
    "RESEARCH_PATH": {"max_prompt_tokens": 1200, "max_completion_tokens": 512},
    "DEEP_REASONING_PATH": {"max_prompt_tokens": 2500, "max_completion_tokens": 1024},
    "CODING_PATH": {"max_prompt_tokens": 2500, "max_completion_tokens": 1024},
    "AGENT_EXECUTION_PATH": {"max_prompt_tokens": 2000, "max_completion_tokens": 512},
}


class ContextOptimizer:
    """Manages dynamic context budgeting and memory relevance filtering."""

    @classmethod
    def should_skip_rag_retrieval(cls, intent: str, query: str) -> bool:
        """Determines if cross-chat RAG retrieval should be completely skipped."""
        intents_to_skip = {
            "GREETING",
            "SIMPLE_FACTUAL",
            "FOLLOW_UP",
            "COMPANY_EXPLANATION",
            "DEVICE_COMMAND",
            "MATH_CALCULATION",
        }
        if intent in intents_to_skip:
            return True

        ql = query.lower()
        if any(w in ql for w in ["who is", "who founded", "ceo of", "founder of", "pm of", "tell me about", "what is", "overview of"]):
            return True

        # Only search memory if user explicitly asks for personal memory or past notes
        if any(w in ql for w in ["my note", "remind me", "did i mention", "my favorite", "my preference", "what did i say"]):
            return False

        return True

    @classmethod
    def filter_rag_memories(
        cls,
        memories: List[Dict[str, Any]],
        intent: str,
        query: str,
        max_items: int = 3,
        min_similarity: float = 0.72,
    ) -> List[Dict[str, Any]]:
        """Filters memories down to the top relevant subset, avoiding memory dumps."""
        if cls.should_skip_rag_retrieval(intent, query):
            return []

        filtered = []
        seen_texts = set()

        for m in memories:
            content = (m.get("content") or "").strip()
            if not content or content in seen_texts:
                continue
            sim = m.get("similarity", 1.0)
            if sim >= min_similarity:
                filtered.append(m)
                seen_texts.add(content)
                if len(filtered) >= max_items:
                    break

        return filtered

    @classmethod
    def prune_conversation_history(
        cls,
        history: Optional[List[Dict[str, str]]],
        active_entity: Optional[str] = None,
        max_turns: int = 3,
    ) -> List[Dict[str, str]]:
        """Keeps only the most recent relevant conversational turns."""
        if not history:
            return []

        valid_turns = [
            turn for turn in history
            if turn.get("role") in ("user", "assistant") and turn.get("content", "").strip()
        ]

        if len(valid_turns) <= max_turns:
            return valid_turns

        return valid_turns[-max_turns:]

    @classmethod
    def get_budget(cls, execution_path: str) -> Dict[str, int]:
        return PATH_TOKEN_BUDGETS.get(
            execution_path,
            {"max_prompt_tokens": 600, "max_completion_tokens": 256},
        )
