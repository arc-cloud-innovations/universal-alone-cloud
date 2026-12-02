"""Stone 3.0 Inverted and Vector Index.

Provides keyword indexing and hybrid vector matching over memories.
"""

from __future__ import annotations
import re
from typing import Dict, List, Set, Tuple
from .embeddings import cosine_similarity


class MemoryIndex:
    """Manages in-memory inverted indices and vector comparisons."""

    def __init__(self):
        self._inverted_index: Dict[str, Set[str]] = {}  # token -> set(memory_id)

    @staticmethod
    def tokenize(text: str) -> List[str]:
        if not text:
            return []
        return [w.lower() for w in re.findall(r"\b\w+\b", text) if len(w) > 1]

    def index_memory(self, memory_id: str, content: str) -> None:
        tokens = self.tokenize(content)
        for token in tokens:
            if token not in self._inverted_index:
                self._inverted_index[token] = set()
            self._inverted_index[token].add(memory_id)

    def remove_memory(self, memory_id: str) -> None:
        for token in list(self._inverted_index.keys()):
            self._inverted_index[token].discard(memory_id)
            if not self._inverted_index[token]:
                del self._inverted_index[token]

    def keyword_search(
        self, query: str, candidate_ids: Set[str]
    ) -> List[Tuple[str, float]]:
        """Score candidates using token overlap against query."""
        query_tokens = self.tokenize(query)
        if not query_tokens:
            return [(cid, 0.0) for cid in candidate_ids]

        scores = []
        for cid in candidate_ids:
            # Count matches
            matches = sum(
                1 for t in query_tokens if cid in self._inverted_index.get(t, set())
            )
            overlap_ratio = matches / len(query_tokens)
            scores.append((cid, overlap_ratio))

        return sorted(scores, key=lambda x: x[1], reverse=True)

    def vector_search(
        self,
        query_vector: List[float],
        memory_vectors: Dict[str, List[float]],
        candidate_ids: Set[str],
    ) -> List[Tuple[str, float]]:
        """Score candidate memories using cosine similarity of embeddings."""
        scores = []
        for cid in candidate_ids:
            vec = memory_vectors.get(cid)
            sim = cosine_similarity(query_vector, vec) if vec else 0.0
            scores.append((cid, sim))

        return sorted(scores, key=lambda x: x[1], reverse=True)
