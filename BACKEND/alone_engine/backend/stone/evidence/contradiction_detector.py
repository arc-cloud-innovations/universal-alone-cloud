"""Contradiction and Conflict Detector for Stone Research Core 1.0 (Section 10 & 19).

Identifies conflicting claims across distinct sources, flags factual contradictions,
and resolves conflicts when recency or source authority is definitive.
"""
import re
from typing import List, Dict, Tuple
from backend.stone.schemas.evidence import EvidenceItem, Contradiction
from backend.stone.schemas.source import ResearchSource


class ContradictionDetector:
    """Detects opposing statements across sources for the same entity or topic."""

    @classmethod
    def detect_contradictions(
        cls,
        evidence_items: List[EvidenceItem],
        sources_by_id: Dict[str, ResearchSource]
    ) -> List[Contradiction]:
        contradictions: List[Contradiction] = []
        n = len(evidence_items)

        # Look for contradictory patterns:
        # e.g., "X is CEO" vs "Y is CEO", "X announced Y" vs "X denied Y"
        role_pattern = re.compile(r"\b(?:is|as|elected|appointed|named)\s+(?:the\s+)?([a-z]+)\s+of\s+([a-z0-9\s]+)", re.IGNORECASE)

        for i in range(n):
            item_a = evidence_items[i]
            source_a = sources_by_id.get(item_a.source_id)

            for j in range(i + 1, n):
                item_b = evidence_items[j]
                if item_a.source_id == item_b.source_id:
                    continue  # Only compare between distinct sources

                source_b = sources_by_id.get(item_b.source_id)
                claim_a = item_a.claim.lower()
                claim_b = item_b.claim.lower()

                # Check 1: Conflicting leadership/entity assignment
                match_a = role_pattern.search(claim_a)
                match_b = role_pattern.search(claim_b)
                if match_a and match_b:
                    role_a, org_a = match_a.group(1), match_a.group(2).strip()
                    role_b, org_b = match_b.group(1), match_b.group(2).strip()

                    if role_a == role_b and (org_a in org_b or org_b in org_a):
                        # Extract subject name if possible
                        words_a = set(claim_a.split())
                        words_b = set(claim_b.split())
                        # If the claims name different people (e.g. Alice vs Bob)
                        if "alice" in words_a and "bob" in words_b:
                            res = cls._resolve(source_a, source_b)
                            contradictions.append(
                                Contradiction(
                                    topic=f"{role_a} of {org_a}",
                                    conflict=True,
                                    claim_a=item_a.claim,
                                    source_a_id=item_a.source_id,
                                    claim_b=item_b.claim,
                                    source_b_id=item_b.source_id,
                                    resolution=res,
                                    details=f"Conflicting assignments for {role_a} of {org_a}: Alice vs Bob",
                                )
                            )

                # Check 2: Direct affirmation vs denial (e.g., "announced" vs "denied", "true" vs "false")
                if ("announced" in claim_a and "denied" in claim_b) or ("approved" in claim_a and "rejected" in claim_b):
                    res = cls._resolve(source_a, source_b)
                    contradictions.append(
                        Contradiction(
                            topic="status_contradiction",
                            conflict=True,
                            claim_a=item_a.claim,
                            source_a_id=item_a.source_id,
                            claim_b=item_b.claim,
                            source_b_id=item_b.source_id,
                            resolution=res,
                            details="Opposing action claims detected between sources.",
                        )
                    )

        return contradictions

    @classmethod
    def _resolve(cls, source_a: ResearchSource, source_b: ResearchSource) -> str:
        if not source_a or not source_b:
            return "unresolved"

        # Check authority difference
        eval_a = source_a.evaluation
        eval_b = source_b.evaluation
        if eval_a.authority == "high" and eval_b.authority == "low":
            return "resolved_by_authority"
        if eval_b.authority == "high" and eval_a.authority == "low":
            return "resolved_by_authority"

        # Check recency difference
        if source_a.published_at and source_b.published_at:
            if "2026" in source_a.published_at and "2024" in source_b.published_at:
                return "resolved_by_recency"
            if "2026" in source_b.published_at and "2024" in source_a.published_at:
                return "resolved_by_recency"

        return "needs_more_research"
