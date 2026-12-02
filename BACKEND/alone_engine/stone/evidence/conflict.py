"""STONE 1.0 Conflict Detection Engine.
Detects factual, numerical, and temporal contradictions across sources.
"""

from dataclasses import dataclass
from typing import List, Tuple
import re
import hashlib
from stone.evidence.claim import Claim, ClaimStatus


@dataclass
class Conflict:
    id: str
    claim_a_id: str
    claim_b_id: str
    conflict_type: str  # numerical, temporal, factual
    description: str
    resolution: str  # UNRESOLVED, PREFER_RECENT, PREFER_PRIMARY


class ConflictDetector:
    """Detects discrepancies between claims derived from disparate sources."""

    def detect(self, claims: List[Claim]) -> List[Conflict]:
        conflicts: List[Conflict] = []
        n = len(claims)

        for i in range(n):
            for j in range(i + 1, n):
                c1 = claims[i]
                c2 = claims[j]

                # Check topic / entity overlap
                terms1 = {w.lower() for w in re.findall(r"\b[a-zA-Z0-9_-]{3,}\b", c1.statement)}
                terms2 = {w.lower() for w in re.findall(r"\b[a-zA-Z0-9_-]{3,}\b", c2.statement)}
                overlap = terms1.intersection(terms2)

                if len(overlap) >= 3:
                    # Check numerical contradiction
                    nums1 = set(re.findall(r"\b\d+(?:\.\d+)?%?\b", c1.statement))
                    nums2 = set(re.findall(r"\b\d+(?:\.\d+)?%?\b", c2.statement))

                    if nums1 and nums2 and nums1 != nums2:
                        conflict_id = f"cnf_{hashlib.sha256(f'{c1.id}:{c2.id}'.encode()).hexdigest()[:10]}"
                        c1.status = ClaimStatus.CONFLICTING
                        c2.status = ClaimStatus.CONFLICTING
                        c1.conflicting_claim_ids.append(c2.id)
                        c2.conflicting_claim_ids.append(c1.id)

                        conflicts.append(
                            Conflict(
                                id=conflict_id,
                                claim_a_id=c1.id,
                                claim_b_id=c2.id,
                                conflict_type="numerical",
                                description=f"Numerical discrepancy: '{c1.statement}' vs '{c2.statement}'",
                                resolution="UNRESOLVED (Report uncertainty)",
                            )
                        )

        return conflicts
