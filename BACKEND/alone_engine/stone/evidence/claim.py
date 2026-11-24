"""STONE 1.0 Research Claim Model.
Represents factual statements extracted or generated during research.
"""

from dataclasses import dataclass, field
from enum import Enum
from typing import List, Optional
import hashlib


class ClaimStatus(str, Enum):
    SUPPORTED = "SUPPORTED"
    UNCERTAIN = "UNCERTAIN"
    CONFLICTING = "CONFLICTING"
    UNKNOWN = "UNKNOWN"
    UNVERIFIED = "UNVERIFIED"


@dataclass
class Claim:
    id: str
    statement: str
    topic: str
    status: ClaimStatus = ClaimStatus.UNVERIFIED
    confidence: float = 0.5
    supporting_evidence_ids: List[str] = field(default_factory=list)
    conflicting_claim_ids: List[str] = field(default_factory=list)
    rationale: Optional[str] = None

    @classmethod
    def create(
        cls,
        statement: str,
        topic: str,
        status: ClaimStatus = ClaimStatus.UNVERIFIED,
        confidence: float = 0.5,
    ) -> "Claim":
        claim_hash = hashlib.sha256(statement.strip().lower().encode()).hexdigest()[:12]
        return cls(
            id=f"clm_{claim_hash}",
            statement=statement.strip(),
            topic=topic.strip(),
            status=status,
            confidence=confidence,
        )
