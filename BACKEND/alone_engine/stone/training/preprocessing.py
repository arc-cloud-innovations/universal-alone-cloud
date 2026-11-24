"""
STONE 1.0 — Data Preprocessing
==============================
Text normalization, deduplication, and corpus sharding for Stone 1.0 training.
"""

import re
import hashlib
from typing import List, Set, Generator


class StonePreprocessor:
    """Preprocesses raw documents into clean, deduplicated tokenization streams."""

    @staticmethod
    def clean_text(text: str) -> str:
        """Strips noise, standardizes whitespace and unicode quotes."""
        if not text:
            return ""
        # Normalize quotes
        text = text.replace("“", "\"").replace("”", "\"").replace("‘", "'").replace("’", "'")
        # Collapse excessive whitespace
        text = re.sub(r'[ \t]+', ' ', text)
        text = re.sub(r'\n{3,}', '\n\n', text)
        return text.strip()

    @staticmethod
    def deduplicate(documents: List[str]) -> List[str]:
        """Deduplicates text using MD5 document hashing."""
        seen: Set[str] = set()
        unique_docs: List[str] = []
        for doc in documents:
            cleaned = StonePreprocessor.clean_text(doc)
            if not cleaned:
                continue
            h = hashlib.md5(cleaned.encode("utf-8")).hexdigest()
            if h not in seen:
                seen.add(h)
                unique_docs.append(cleaned)
        return unique_docs

    @staticmethod
    def shard(documents: List[str], shard_size: int = 1000) -> Generator[List[str], None, None]:
        """Yields chunks/shards of documents for distributed or memory-friendly ingestion."""
        for i in range(0, len(documents), shard_size):
            yield documents[i: i + shard_size]
