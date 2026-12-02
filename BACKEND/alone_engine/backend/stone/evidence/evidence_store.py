"""Evidence Store for Stone Research Core 1.0 (Section 21).

In-memory repository and index for evidence items, claims, and detected contradictions.
"""
from typing import Dict, List, Optional
from backend.stone.schemas.evidence import EvidenceItem, ClaimNode, Contradiction


class EvidenceStore:
    """Manages evidence collection, claim grouping, and contradiction tracking."""

    def __init__(self):
        self.evidence: Dict[str, EvidenceItem] = {}
        self.claims: Dict[str, ClaimNode] = {}
        self.contradictions: List[Contradiction] = []
        self._by_source: Dict[str, List[str]] = {}

    def add_evidence(self, item: EvidenceItem) -> None:
        self.evidence[item.evidence_id] = item
        if item.source_id not in self._by_source:
            self._by_source[item.source_id] = []
        self._by_source[item.source_id].append(item.evidence_id)

    def add_claim(self, claim: ClaimNode) -> None:
        self.claims[claim.claim_id] = claim

    def add_contradiction(self, contradiction: Contradiction) -> None:
        self.contradictions.append(contradiction)

    def get_evidence_by_source(self, source_id: str) -> List[EvidenceItem]:
        ids = self._by_source.get(source_id, [])
        return [self.evidence[eid] for eid in ids if eid in self.evidence]

    def all_evidence(self) -> List[EvidenceItem]:
        return list(self.evidence.values())

    def all_claims(self) -> List[ClaimNode]:
        return list(self.claims.values())

    def all_contradictions(self) -> List[Contradiction]:
        return list(self.contradictions)
