"""
Long-Term Memory Engine
=======================
Explicit user preference, facts, and profile persistence.
"""

from typing import Dict, Any, List, Optional
import time


class LongTermMemory:
    """Stores persistent facts and preferences intentionally confirmed by user."""

    def __init__(self):
        self._memories: List[Dict[str, Any]] = []

    def remember(self, text: str, category: str = "preference", tags: Optional[List[str]] = None) -> Dict[str, Any]:
        item = {
            "text": text,
            "category": category,
            "tags": tags or [],
            "timestamp": time.time()
        }
        self._memories.append(item)
        return item

    def get_all(self) -> List[str]:
        return [m["text"] for m in self._memories]

    def clear(self):
        self._memories.clear()
