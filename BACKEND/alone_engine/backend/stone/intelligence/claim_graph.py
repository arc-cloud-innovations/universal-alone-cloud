"""Claim Graph and Conflict Topology for Stone Research Core 1.1 (Section 15).

Represents connections between Claims, Supporting Evidence, and Retrieved Sources,
mapping conflicts and chronological supersessions.
"""
from typing import Dict, List, Optional, Set
from pydantic import BaseModel, Field
import uuid


class GraphEdge(BaseModel):
    source_id: str
    target_id: str
    relation: str  # "supported_by", "originates_from", "conflicts_with", "superseded_by"


class ClaimNode11(BaseModel):
    claim_id: str = Field(default_factory=lambda: str(uuid.uuid4()))
    text: str
    status: str = "supported"  # "supported", "partially_supported", "conflicting", "unsupported", "outdated"
    evidence_ids: List[str] = Field(default_factory=list)
    source_ids: List[str] = Field(default_factory=list)
    conflicting_claim_ids: List[str] = Field(default_factory=list)
    superseded_by_claim_id: Optional[str] = None


class ClaimGraph:
    """Graph structure maintaining claim verification states and contradiction edges."""

    def __init__(self):
        self.claims: Dict[str, ClaimNode11] = {}
        self.edges: List[GraphEdge] = []

    def add_claim(
        self,
        text: str,
        evidence_ids: Optional[List[str]] = None,
        source_ids: Optional[List[str]] = None,
        claim_id: Optional[str] = None,
        confidence: Optional[float] = None,
    ) -> ClaimNode11:
        # Check if identical claim already registered
        for c in self.claims.values():
            if c.text.lower().strip() == text.lower().strip():
                if evidence_ids:
                    for eid in evidence_ids:
                        if eid not in c.evidence_ids:
                            c.evidence_ids.append(eid)
                if source_ids:
                    for sid in source_ids:
                        if sid not in c.source_ids:
                            c.source_ids.append(sid)
                return c

        claim = ClaimNode11(
            claim_id=claim_id or str(uuid.uuid4()),
            text=text,
            evidence_ids=evidence_ids or [],
            source_ids=source_ids or []
        )
        self.claims[claim.claim_id] = claim

        if evidence_ids:
            for eid in evidence_ids:
                self.edges.append(GraphEdge(source_id=claim.claim_id, target_id=eid, relation="supported_by"))

        return claim

    def add_conflict(self, claim_id_a: str, claim_id_b: str) -> None:
        if claim_id_a in self.claims and claim_id_b in self.claims:
            claim_a = self.claims[claim_id_a]
            claim_b = self.claims[claim_id_b]

            claim_a.status = "conflicting"
            claim_b.status = "conflicting"

            if claim_id_b not in claim_a.conflicting_claim_ids:
                claim_a.conflicting_claim_ids.append(claim_id_b)
            if claim_id_a not in claim_b.conflicting_claim_ids:
                claim_b.conflicting_claim_ids.append(claim_id_a)

            self.edges.append(GraphEdge(source_id=claim_id_a, target_id=claim_id_b, relation="conflicts_with"))

    def mark_conflict(self, claim_id_a: str, claim_id_b: str) -> None:
        """Alias for add_conflict."""
        self.add_conflict(claim_id_a, claim_id_b)

    def mark_outdated(self, old_claim_id: str, new_claim_id: str) -> None:
        if old_claim_id in self.claims:
            self.claims[old_claim_id].status = "outdated"
            self.claims[old_claim_id].superseded_by_claim_id = new_claim_id
            self.edges.append(GraphEdge(source_id=old_claim_id, target_id=new_claim_id, relation="superseded_by"))

    def mark_superseded(self, outdated_claim_id: Optional[str] = None, new_claim_id: Optional[str] = None, old_claim_id: Optional[str] = None) -> None:
        """Alias for mark_outdated."""
        target_old = outdated_claim_id or old_claim_id
        if target_old and new_claim_id:
            self.mark_outdated(target_old, new_claim_id)

    def get_supported_claims(self) -> List[ClaimNode11]:
        return [c for c in self.claims.values() if c.status in ("supported", "partially_supported")]

    def get_conflicting_claims(self) -> List[ClaimNode11]:
        return [c for c in self.claims.values() if c.status == "conflicting"]
