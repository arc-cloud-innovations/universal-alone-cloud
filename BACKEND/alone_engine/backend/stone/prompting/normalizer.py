"""
Stone Prompt Normalizer & Language Intelligence
===============================================
Normalizes user input while strictly preserving raw wording (Section 5, 20).
Detects code-switching (Telugu, Hindi, English) and normalizes conversational idioms.
"""

import re
from typing import Tuple, Dict, Any, Optional


TELUGU_KEYWORDS = [
    "cheppu", "gurinchi", "enti", "ela", "eppudu", "ekkada", "koncham", "chudu", "cheyyi", "pettuko"
]

HINDI_KEYWORDS = [
    "batao", "kya", "kaise", "kab", "kaha", "thoda", "karo", "dikhao", "samjhao"
]


class PromptNormalizer:
    """Normalizes raw input, identifies language/code-switching, and structures requests."""

    @classmethod
    def normalize(cls, raw_input: str, context: Optional[Dict[str, Any]] = None) -> Tuple[str, str, Dict[str, Any]]:
        """
        Normalizes raw user input without destroying meaning.
        Returns:
            (normalized_input: str, detected_language: str, language_metadata: dict)
        """
        text = (raw_input or "").strip()
        lower = text.lower()

        # 1. Detect language / Code-switching (Section 20)
        detected_lang = "English"
        is_mixed = False

        has_telugu = any(re.search(r"\b" + kw + r"\b", lower) for kw in TELUGU_KEYWORDS)
        has_hindi = any(re.search(r"\b" + kw + r"\b", lower) for kw in HINDI_KEYWORDS)

        has_english_words = bool(re.search(r"[a-zA-Z]{3,}", text))

        if has_telugu:
            detected_lang = "Telugu/English" if has_english_words else "Telugu"
            is_mixed = has_english_words
        elif has_hindi:
            detected_lang = "Hindi/English" if has_english_words else "Hindi"
            is_mixed = has_english_words

        lang_meta = {
            "primary_language": "Telugu" if has_telugu else ("Hindi" if has_hindi else "English"),
            "code_switching": is_mixed,
            "detected_language": detected_lang
        }

        # 2. Normalize conversational idioms to clean semantic representation
        normalized = text

        # Telugu normalization: "X gurinchi koncham detailed ga cheppu" -> "Explain X in detail"
        if has_telugu:
            if "gurinchi" in lower and "cheppu" in lower:
                subject = lower.split("gurinchi")[0].strip()
                depth_part = " in detail" if ("detailed" in lower or "koncham" in lower) else ""
                normalized = f"Explain {subject}{depth_part}"

        # Hindi normalization: "X ke baare me batao" -> "Tell me about X"
        elif has_hindi:
            if "ke baare me" in lower or "kya hai" in lower:
                subject = re.split(r"ke baare me|kya hai", lower)[0].strip()
                normalized = f"Explain {subject}"

        # Conversational English slang / colloquial phrasing normalization
        if re.search(r"\btell me more about that\b", lower):
            topic = re.sub(r"^.*?tell me more about that\s*", "", lower).rstrip(".?")
            normalized = f"Provide additional details on the previously discussed topic {topic}".strip()

        return normalized, detected_lang, lang_meta
