"""
Stone Prompt Classifier & Follow-up Intelligence
================================================
Classifies user intent across all canonical Stone intents and identifies
follow-ups vs new questions (Sections 6, 7, 34, 35).
"""

import re
from typing import Tuple, Dict, Any, Optional, List
from backend.stone.prompting.schemas import StoneIntent


class IntentClassifier:
    """Classifies user intent and resolves conversational follow-ups."""

    FOLLOW_UP_PATTERNS = [
        re.compile(r"^(?:tell me more|more|continue|go deeper|explain further|give more information|what else|anything else)\b", re.IGNORECASE),
        re.compile(r"^(?:what about|how about)\s+([^?]+)", re.IGNORECASE),
        re.compile(r"\b(?:his|her|its|their|the previous|that)\s+(?:career|revenue|salary|history|features|details|work|price|ceo|strategy)\b", re.IGNORECASE),
        re.compile(r"^(?:and|also|plus)\s+", re.IGNORECASE),
    ]

    @classmethod
    def classify(
        cls,
        raw_input: str,
        normalized_input: str,
        context: Optional[Dict[str, Any]] = None
    ) -> Tuple[StoneIntent, float, Dict[str, Any]]:
        """
        Classifies prompt into a StoneIntent with confidence score and meta attributes.
        Returns:
            (intent: StoneIntent, confidence: float, details: dict)
        """
        text = raw_input.strip()
        lower = text.lower()
        has_prior_topic = bool(context and (context.get("last_topic") or context.get("current_entity") or context.get("previous_answer")))

        details: Dict[str, Any] = {
            "is_follow_up": False,
            "target_entity": None,
            "parent_topic": context.get("last_topic") if context else None
        }

        # 1. Check Follow-Up Patterns (Section 7 & 35)
        for pattern in cls.FOLLOW_UP_PATTERNS:
            match = pattern.search(lower)
            if match:
                details["is_follow_up"] = True
                if match.groups() and match.group(1):
                    details["target_entity"] = match.group(1).strip()
                elif context and context.get("current_entity"):
                    details["target_entity"] = context.get("current_entity")

                return StoneIntent.FOLLOW_UP, 0.96, details

        if lower in ["tell me more", "more", "continue", "go on"]:
            details["is_follow_up"] = True
            details["target_entity"] = (context.get("current_entity") if context else None) or (context.get("last_topic") if context else None)
            return StoneIntent.FOLLOW_UP, 0.98, details

        # 2. Vision / Screen Understanding (Section 33)
        if any(kw in lower for kw in ["screen", "button on my screen", "look at my screen", "what is on my screen", "what button"]):
            return StoneIntent.SCREEN_UNDERSTANDING, 0.95, details

        # 3. Agent Task / Android Execution (Section 32)
        if any(lower.startswith(prefix) for prefix in ["open ", "launch ", "tap ", "click ", "type into ", "send message ", "close "]):
            return StoneIntent.AGENT_TASK, 0.93, details

        # 4. Deep Research (Section 31 & 50)
        if "deep research" in lower or "research this deeply" in lower or (lower.startswith("research ") and "deep" in lower):
            return StoneIntent.DEEP_RESEARCH, 0.95, details

        # 5. Calculation / Math
        if any(char in lower for char in ["+", "-", "*", "/", "%"]) and any(c.isdigit() for c in lower) or "calculate" in lower:
            return StoneIntent.CALCULATION, 0.96, details

        # 6. Current Information / Search
        if any(kw in lower for kw in ["current ", "latest ", "today", "now", "stock price", "who is the current"]):
            return StoneIntent.CURRENT_INFORMATION, 0.94, details

        # 7. Comparison
        if "compare" in lower or "vs" in lower or "versus" in lower or "difference between" in lower:
            return StoneIntent.COMPARISON, 0.92, details

        # 8. Coding & Debugging
        if any(kw in lower for kw in ["fix this code", "fix error", "fix this kotlin error", "debug", "traceback", "exception in", "compile error", "type mismatch", "nullpointerexception"]) or ("fix" in lower and "error" in lower):
            return StoneIntent.DEBUGGING, 0.94, details
        if any(kw in lower for kw in ["write code", "implement", "kotlin code", "python script", "write function", "create class"]):
            return StoneIntent.CODING, 0.92, details

        # 9. Personal Memory
        if any(kw in lower for kw in ["remember that", "remember this", "save to memory", "forget that", "what was my", "my project", "do you remember"]):
            if "forget" in lower:
                return StoneIntent.MEMORY_FORGET, 0.95, details
            elif any(kw in lower for kw in ["remember that", "remember this", "save to memory"]):
                return StoneIntent.MEMORY_SAVE, 0.95, details
            else:
                return StoneIntent.MEMORY_RECALL, 0.92, details

        # 10. Summary & Explanation
        if "summarize" in lower or "summary" in lower or "tl;dr" in lower:
            return StoneIntent.SUMMARY, 0.92, details
        if lower.startswith("explain ") or "how does" in lower or "why does" in lower:
            return StoneIntent.EXPLANATION, 0.90, details

        # 11. General Question or Chat
        if lower.startswith("who ") or lower.startswith("what ") or lower.startswith("where ") or lower.startswith("when ") or lower.endswith("?"):
            return StoneIntent.QUESTION, 0.88, details

        if lower in ["hi", "hello", "hey", "how are you", "good morning", "good evening"]:
            return StoneIntent.CHAT, 0.95, details

        return StoneIntent.QUESTION, 0.75, details
