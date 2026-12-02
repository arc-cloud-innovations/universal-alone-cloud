"""ALONE Model 1 — Capability Router.
Determines whether a user request requires Conversation Intelligence,
Reasoning Intelligence, or a Combined workflow.
"""

import re
from typing import Dict, Any
from model_1.general_intelligence.data.response_schemas import CapabilityType


class CapabilityRouter:
    """Routes requests to Conversation, Reasoning, or Combined capabilities."""

    # Patterns indicating mathematical or quantitative calculation
    MATH_PATTERNS = [
        r"\b(calculate|compute|solve|math|equation|arithmetic)\b",
        r"\b(add|sum|subtract|difference|multiply|product|divide|quotient)\b",
        r"%",
        r"\b(percentage|percent|ratio|proportion|fraction)\b",
        r"\b\d+\s*(?:%|percent)\b",
        r"\b(spent|remains|remaining|total expense|leftover|balance)\b",
        r"\d+[\s]*[\+\-\*\/xX\^][\s]*\d+",
        r"[₹$€£]\s*[\d,]+"
    ]

    # Patterns indicating logical deduction, comparison, or problem solving
    LOGIC_PATTERNS = [
        r"\bif\b.*,\s*(?:then\s+|it\s+is\s+|what\s+happens)",
        r"\b(all\s+[a-zA-Z]+\s+are|no\s+[a-zA-Z]+\s+are|some\s+[a-zA-Z]+\s+are)\b",
        r"\b(therefore|conclude|conclusion|premise|syllogism)\b",
        r"\b(cause and effect|what happens to|contradiction|is it possible for|is it possible that)\b",
        r"\bentirely\s+[a-zA-Z]+\s+and\s+entirely\s+[a-zA-Z]+\b",
        r"\b(compare|contrast|difference between|vs\.?)\b",
        r"\b(how to solve|best approach|solve a)\b"
    ]

    # Patterns indicating conversational questions, explanations, definitions
    CONVERSATION_PATTERNS = [
        r"^(hi|hello|hey|greetings|good morning|good afternoon|good evening)\b",
        r"\b(who are you|what is your name|how are you|tell me about yourself)\b",
        r"\b(what is|what are|define|definition of|meaning of|explain|summarize)\b",
        r"\b(tell me a story|chat with me|can we talk)\b"
    ]

    @classmethod
    def route(cls, text: str) -> CapabilityType:
        """Evaluates input text and returns the appropriate CapabilityType."""
        lower = text.lower().strip()

        has_math = any(bool(re.search(pat, lower)) for pat in cls.MATH_PATTERNS)
        has_logic = any(bool(re.search(pat, lower)) for pat in cls.LOGIC_PATTERNS)
        has_reasoning = has_math or has_logic

        has_convo = any(bool(re.search(pat, lower)) for pat in cls.CONVERSATION_PATTERNS)
        
        # Check for combined indicators (e.g. "calculate ... and explain it", or scenario with budget + explanation)
        has_explanation_request = bool(re.search(r"\b(and explain|explain it|why|tell me how|in detail)\b", lower))

        if has_reasoning and (has_explanation_request or (has_convo and len(lower.split()) > 7) or "spent" in lower):
            return CapabilityType.COMBINED
        elif has_reasoning:
            return CapabilityType.REASONING
        else:
            return CapabilityType.CONVERSATION
