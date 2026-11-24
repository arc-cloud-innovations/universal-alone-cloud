"""ALONE Model 1 — Conversation Language Understanding.
Analyzes user utterances, classifies conversational intents, extracts entities, and handles language variations.
"""

import re
from typing import Dict, Any, List, Optional


class LanguageUnderstanding:
    """Natural Language Understanding (NLU) module for Conversation Intelligence."""

    INTENTS = {
        "GREETING": r"^(hi|hello|hey|greetings|good\s+(morning|afternoon|evening|day))\b",
        "IDENTITY": r"\b(who\s+are\s+you|what\s+is\s+your\s+name|what\s+can\s+you\s+do|introduce\s+yourself)\b",
        "DEFINITION": r"\b(define|definition\s+of|meaning\s+of|what\s+does\s+.*\s+mean)\b",
        "CONCEPT_EXPLANATION": r"\b(explain|what\s+is|what\s+are|how\s+does\s+.*\s+work|tell\s+me\s+about)\b",
        "SUMMARIZATION": r"\b(summarize|summary\s+of|give\s+a\s+summary|briefly\s+explain|in\s+short)\b",
        "FOLLOW_UP": r"\b(tell\s+me\s+more|elaborate|explain\s+in\s+depth|continue|what\s+else|and\s+then)\b",
        "INSTRUCTION": r"^(write|draft|compose|create|list|give\s+me|show\s+me)\b",
        "CLARIFICATION": r"\b(do\s+you\s+mean|what\s+did\s+you\s+mean|can\s+you\s+clarify)\b"
    }

    @classmethod
    def analyze_utterance(cls, text: str) -> Dict[str, Any]:
        """Extracts intent, entities, topic, and sentence structure."""
        cleaned = text.strip()
        lower = cleaned.lower()

        # 1. Intent Classification
        detected_intent = "GENERAL_QUESTION"
        for intent, pattern in cls.INTENTS.items():
            if re.search(pattern, lower):
                detected_intent = intent
                break

        # 2. Extract potential entities / subject
        entity = None
        topic_match = re.search(
            r"(?:explain\s+(?:what\s+(?:is|a)\s+)?|who\s+(?:proposed|invented|discovered|created|developed|wrote|is|was)\s+(?:the\s+)?|what\s+(?:is|are|was|were)\s+(?:the\s+)?|define\s+|about\s+|meaning\s+of\s+)([a-zA-Z0-9_\s\-]+)",
            cleaned,
            re.IGNORECASE
        )
        if topic_match:
            raw_entity = topic_match.group(1).strip()
            # Clean trailing formatting or conversational clauses
            cleaned_entity = re.sub(
                r"\b(in\s+two\s+simple\s+paragraphs|in\s+\w+\s+paragraphs|in\s+detail|in\s+short|briefly|please|for\s+me|with\s+examples)\b.*$",
                "",
                raw_entity,
                flags=re.IGNORECASE
            ).strip()
            # Remove trailing punctuation or "is" / "are"
            cleaned_entity = re.sub(r"[\?\.\!]+$", "", cleaned_entity).strip()
            cleaned_entity = re.sub(r"\b(is|are|was|were)\b$", "", cleaned_entity, flags=re.IGNORECASE).strip()
            if cleaned_entity:
                entity = cleaned_entity

        # 3. Detect follow-up pronouns
        has_pronoun_reference = bool(re.search(r"\b(it|he|she|they|this|that|him|her|them|the\s+same)\b", lower))

        # 4. Check whether utterance is question or directive
        is_question = cleaned.endswith("?") or bool(re.match(r"^(who|what|where|when|why|how|can|could|is|are|does|do)\b", lower))

        return {
            "intent": detected_intent,
            "entity": entity,
            "is_question": is_question,
            "has_pronoun_reference": has_pronoun_reference,
            "word_count": len(cleaned.split()),
            "normalized_text": cleaned
        }

