"""Text Cleaner for Stone Research Core 1.0 (Section 7).

Normalizes whitespace, removes common boilerplate phrases, navigation noise,
and cleans extracted webpage text.
"""
import re
import unicodedata

# Common cookie/banner and boilerplate regex patterns
BOILERPLATE_PATTERNS = [
    re.compile(r"we use cookies to ensure.*?(accept|agree|continue)", re.IGNORECASE),
    re.compile(r"by clicking [\"']accept all[\"'].*?privacy policy", re.IGNORECASE),
    re.compile(r"all rights reserved\.?", re.IGNORECASE),
    re.compile(r"terms of (service|use) \| privacy policy", re.IGNORECASE),
    re.compile(r"sign up for our newsletter.*?(subscribe|email)", re.IGNORECASE),
    re.compile(r"skip to main content", re.IGNORECASE),
]


class TextCleaner:
    """Provides sanitization and normalization for raw extracted text."""

    @classmethod
    def clean(cls, text: str) -> str:
        """Cleans and normalizes text extracted from HTML."""
        if not text:
            return ""

        # 1. Unicode normalization (NFKC)
        text = unicodedata.normalize("NFKC", text)

        # 2. Replace non-breaking spaces and exotic whitespace with standard spaces
        text = text.replace("\u00a0", " ").replace("\u200b", "").replace("\ufeff", "")

        # 3. Strip known boilerplate patterns
        for pattern in BOILERPLATE_PATTERNS:
            text = pattern.sub("", text)

        # 4. Collapse consecutive spaces and tabs
        text = re.sub(r"[ \t]+", " ", text)

        # 5. Clean up line breaks (preserve maximum 2 newlines for paragraph separation)
        lines = [line.strip() for line in text.splitlines()]
        cleaned_lines = []
        consecutive_empty = 0

        for line in lines:
            if not line:
                consecutive_empty += 1
                if consecutive_empty <= 1:
                    cleaned_lines.append("")
            else:
                consecutive_empty = 0
                cleaned_lines.append(line)

        return "\n".join(cleaned_lines).strip()
