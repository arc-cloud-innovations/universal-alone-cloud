"""STONE 1.0 Evidence Link Model.
Binds claims to passages and sources with verification confidence.
"""

from dataclasses import dataclass
from typing import Optional
import hashlib


@dataclass
class Evidence:
    id: str
    claim_id: str
    source_id: str
    passage_id: str
    quote: str
    support_type: str = "direct"  # direct, indirect, refutation
    confidence: float = 1.0
    notes: Optional[str] = None

    @classmethod
    def create(
        cls,
        claim_id: str,
        source_id: str,
        passage_id: str,
        quote: str,
        support_type: str = "direct",
        confidence: float = 1.0,
    ) -> "Evidence":
        ev_hash = hashlib.sha256(f"{claim_id}:{passage_id}:{quote[:50]}".encode()).hexdigest()[:12]
        return cls(
            id=f"ev_{ev_hash}",
            claim_id=claim_id,
            source_id=source_id,
            passage_id=passage_id,
            quote=quote.strip(),
            support_type=support_type,
            confidence=confidence,
        )
