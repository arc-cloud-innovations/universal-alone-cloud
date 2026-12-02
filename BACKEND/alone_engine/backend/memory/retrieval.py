"""
Memory Retrieval Engine
=======================
Selects most relevant context memories based on semantic keyword scoring.
"""

from typing import List, Dict, Any


class MemoryRetriever:
    """Scores and retrieves relevant memories for user queries."""

    @staticmethod
    def retrieve_relevant(query: str, memories: List[str], top_k: int = 3) -> List[str]:
        if not memories or not query.strip():
            return []

        query_tokens = set(query.lower().split())
        scored = []
        for mem in memories:
            mem_tokens = set(mem.lower().split())
            overlap = len(query_tokens.intersection(mem_tokens))
            if overlap > 0:
                scored.append((overlap, mem))

        scored.sort(key=lambda x: x[0], reverse=True)
        return [item[1] for item in scored[:top_k]]
