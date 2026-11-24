"""Duplicate and Syndication Detector for Stone Research Core 1.0 (Section 9).

Detects duplicate or syndicated content across retrieved sources using canonical URL
matching and n-gram shingle / Jaccard similarity.
"""
from typing import List, Set, Optional, Tuple
from backend.stone.schemas.source import ResearchSource


class DuplicateDetector:
    """Identifies exact and near-duplicate sources to avoid counting syndicated copies as independent consensus."""

    def __init__(self, similarity_threshold: float = 0.75):
        self.similarity_threshold = similarity_threshold

    @staticmethod
    def _shingles(text: str, k: int = 4) -> Set[str]:
        words = text.lower().split()
        if len(words) < k:
            return set(words)
        return {" ".join(words[i:i+k]) for i in range(len(words) - k + 1)}

    @classmethod
    def jaccard_similarity(cls, text_a: str, text_b: str) -> float:
        set_a = cls._shingles(text_a)
        set_b = cls._shingles(text_b)
        if not set_a or not set_b:
            return 0.0
        intersection = len(set_a & set_b)
        union = len(set_a | set_b)
        return intersection / union if union > 0 else 0.0

    def check_duplicate(
        self,
        candidate: ResearchSource,
        existing_sources: List[ResearchSource]
    ) -> Tuple[bool, Optional[str]]:
        """Checks if candidate is a duplicate of any source in existing_sources.

        Returns (is_duplicate: bool, original_source_id: Optional[str])
        """
        cand_canonical = candidate.canonical_url or candidate.url

        for source in existing_sources:
            if source.source_id == candidate.source_id:
                continue

            # 1. Canonical URL check
            src_canonical = source.canonical_url or source.url
            if cand_canonical and src_canonical and cand_canonical.rstrip("/").lower() == src_canonical.rstrip("/").lower():
                return True, source.source_id

            # 2. Text similarity check for substantial texts
            if len(candidate.clean_text) > 100 and len(source.clean_text) > 100:
                sim = self.jaccard_similarity(candidate.clean_text, source.clean_text)
                if sim >= self.similarity_threshold:
                    return True, source.source_id

        return False, None
