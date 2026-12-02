"""Stone 3.0 Embedding Provider Abstraction and Cosine Math.

Section 27:
Provides an extensible EmbeddingProvider abstraction without hard-coded model vendors.
Includes a robust, zero-dependency local embedding provider for instant offline execution,
with fallback and similarity calculation.
"""

from __future__ import annotations
import math
import re
import hashlib
from typing import List, Protocol, runtime_checkable


@runtime_checkable
class EmbeddingProvider(Protocol):
    """Protocol for embedding providers."""

    async def embed(self, text: str) -> List[float]:
        """Embed a single text string into a float vector."""
        ...


class LocalDeterministicEmbeddingProvider:
    """Local, offline, deterministic embedding provider.

    Uses a 64-dimensional feature hashing projection + n-gram term weighting
    with L2-normalization. Requires no external models or network access.
    """

    def __init__(self, dimension: int = 64):
        self.dimension = dimension

    async def embed(self, text: str) -> List[float]:
        if not text or not text.strip():
            return [0.0] * self.dimension

        cleaned = text.lower()
        tokens = re.findall(r"\b\w+\b", cleaned)
        if not tokens:
            return [0.0] * self.dimension

        vector = [0.0] * self.dimension

        # Unigrams and bigrams
        terms = list(tokens)
        for i in range(len(tokens) - 1):
            terms.append(f"{tokens[i]}_{tokens[i+1]}")

        for term in terms:
            # Deterministic hash to dimension
            h = int(hashlib.sha256(term.encode("utf-8")).hexdigest(), 16)
            idx = h % self.dimension
            sign = 1.0 if ((h >> 8) % 2 == 0) else -1.0
            vector[idx] += sign

        # L2 normalize
        norm = math.sqrt(sum(v * v for v in vector))
        if norm > 0.0:
            vector = [v / norm for v in vector]

        return vector


def cosine_similarity(v1: List[float], v2: List[float]) -> float:
    """Compute cosine similarity between two float vectors."""
    if not v1 or not v2 or len(v1) != len(v2):
        return 0.0

    dot = sum(a * b for a, b in zip(v1, v2))
    norm1 = math.sqrt(sum(a * a for a in v1))
    norm2 = math.sqrt(sum(b * b for b in v2))

    if norm1 == 0.0 or norm2 == 0.0:
        return 0.0
    return max(0.0, min(1.0, dot / (norm1 * norm2)))
