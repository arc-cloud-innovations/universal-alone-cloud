"""STONE 1.0 Evidence Passage Model.
Represents discrete extracted textual excerpts from sources.
"""

from dataclasses import dataclass
from typing import Optional
import hashlib


@dataclass
class Passage:
    id: str
    source_id: str
    text: str
    section_heading: Optional[str] = None
    char_start: int = 0
    char_end: int = 0
    relevance_score: float = 1.0

    @classmethod
    def create(
        cls,
        source_id: str,
        text: str,
        section_heading: Optional[str] = None,
        char_start: int = 0,
        char_end: int = 0,
        relevance_score: float = 1.0,
    ) -> "Passage":
        content_hash = hashlib.sha256(f"{source_id}:{text[:100]}".encode()).hexdigest()[:12]
        passage_id = f"pas_{content_hash}"
        return cls(
            id=passage_id,
            source_id=source_id,
            text=text.strip(),
            section_heading=section_heading,
            char_start=char_start,
            char_end=char_end,
            relevance_score=relevance_score,
        )
