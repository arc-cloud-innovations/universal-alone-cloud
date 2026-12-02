"""Shared Tokenization Primitives."""
import re
from typing import List

class ByteTokenizer:
    """Zero-dependency tokenization engine."""
    def encode(self, text: str) -> List[int]:
        return list(text.encode("utf-8"))

    def decode(self, tokens: List[int]) -> str:
        return bytes(tokens).decode("utf-8", errors="replace")

    def tokenize_words(self, text: str) -> List[str]:
        return re.findall(r"\b\w+\b", text.lower())
