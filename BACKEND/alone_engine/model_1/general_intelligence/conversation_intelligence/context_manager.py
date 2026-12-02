"""ALONE Model 1 — Conversation Context Manager.
Resolves conversational pronouns, tracks turn-to-turn entity references, and prunes context windows.
"""

import re
from typing import List, Optional, Dict, Any
from model_1.general_intelligence.data.conversation_schemas import ConversationTurn


class ContextManager:
    """Manages working context and cross-turn reference resolution."""

    PRONOUNS = ["it", "he", "she", "they", "that", "this", "him", "her", "them", "the person", "the author"]

    @classmethod
    def resolve_references(cls, current_utterance: str, history: List[ConversationTurn]) -> str:
        """Resolves pronouns or elliptical follow-ups using previous conversation turns."""
        if not history:
            return current_utterance

        cleaned = current_utterance.strip()
        # Normalize common typo e.g. "thr" -> "the"
        normalized = re.sub(r"\bthr\b", "the", cleaned, flags=re.IGNORECASE)
        lower = normalized.lower()

        # Find the most recently discussed topic or entity from the last turn
        last_turn = history[-1]
        prior_subject = cls._extract_subject(last_turn.user_message, last_turn.assistant_response)

        # Handle pure follow-up phrases like "tell me more", "explain in depth", "more details"
        if lower in ["tell me more", "explain in depth", "more details", "what else", "elaborate", "can you explain more"]:
            if prior_subject:
                return f"Provide more in-depth details about {prior_subject}."

        # Handle pronoun replacement
        if prior_subject:
            # Replace leading "what about it", "who was he", "how does that work"
            for pronoun in cls.PRONOUNS:
                pattern = r"\b" + re.escape(pronoun) + r"\b"
                if re.search(pattern, lower):
                    resolved = re.sub(pattern, prior_subject, normalized, flags=re.IGNORECASE)
                    return resolved

        return normalized

    @classmethod
    def _extract_subject(cls, user_msg: str, assistant_res: str) -> Optional[str]:
        """Extracts the primary subject of a prior turn."""
        # 1. Check if assistant response explicitly named a person or entity
        # e.g., "The theory of relativity was proposed by Albert Einstein..."
        person_match = re.search(r"\b(?:by|named|is|was)\s+([A-Z][a-z]+(?:\s+[A-Z][a-z]+)+)\b", assistant_res)
        if person_match:
            candidate = person_match.group(1).strip()
            if candidate not in ["The Theory", "Special Theory", "General Relativity", "Model Foundation"]:
                return candidate

        # 2. Check bolded terms in assistant response e.g. **Albert Einstein** or **REST API**
        bold_matches = re.findall(r"\*\*([a-zA-Z0-9_\s\-]+)\*\*", assistant_res)
        for b in bold_matches:
            b_clean = b.strip()
            if len(b_clean) > 2 and not b_clean.lower().startswith("step") and "model 1" not in b_clean.lower():
                return b_clean

        # 3. Check patterns in user message
        m = re.search(
            r"(?:who\s+(?:is|was|were|proposed|invented|discovered|created|developed|wrote)|"
            r"what\s+(?:is|was|were|are)|tell\s+me\s+about|define|explain)\s+([a-zA-Z0-9_\s\-]{2,50})",
            user_msg,
            re.IGNORECASE
        )
        if m:
            subj = m.group(1).rstrip("?.!, ").strip()
            subj = re.sub(r"\b(in\s+detail|please|briefly|in\s+two\s+simple\s+paragraphs)\b", "", subj, flags=re.IGNORECASE).strip()
            if subj:
                return subj

        # 4. Fallback to finding capitalized proper noun phrases in assistant response or user message
        words = user_msg.split()
        for w in words:
            if w.istitle() and len(w) > 2 and w.lower() not in ["who", "what", "where", "when", "why", "how", "tell", "explain"]:
                return w

        return None

    @classmethod
    def filter_recent_context(cls, history: List[ConversationTurn], max_turns: int = 5) -> List[ConversationTurn]:
        """Returns the most recent N conversation turns."""
        return history[-max_turns:] if history else []

