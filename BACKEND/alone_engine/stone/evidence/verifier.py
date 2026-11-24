"""STONE 1.0 Source & Claim Verification Engine.
Validates extracted claims against source passages with multi-factor scoring.
"""

from typing import List, Dict, Tuple, Optional
import re
from stone.evidence.source import Source
from stone.evidence.passage import Passage
from stone.evidence.claim import Claim, ClaimStatus
from stone.evidence.evidence import Evidence


class ClaimVerifier:
    """Verifies factual claims against retrieved sources and passages."""

    def verify(
        self,
        claims: List[Claim],
        sources: Dict[str, Source],
        passages: Dict[str, Passage],
    ) -> Tuple[List[Claim], List[Evidence]]:
        verified_claims: List[Claim] = []
        collected_evidence: List[Evidence] = []

        for claim in claims:
            matched_evidence: List[Evidence] = []
            claim_terms = {w.lower() for w in re.findall(r"\b[a-zA-Z0-9_-]{3,}\b", claim.statement)}

            # Cross-reference against passages
            for passage in passages.values():
                source = sources.get(passage.source_id)
                if not source:
                    continue

                passage_text = passage.text.lower()
                overlap = sum(1 for term in claim_terms if term in passage_text)
                overlap_ratio = overlap / max(len(claim_terms), 1)

                if overlap_ratio >= 0.4:
                    # Check for direct numerical or named matches if present
                    numbers_in_claim = re.findall(r"\b\d+(?:\.\d+)?%?\b", claim.statement)
                    num_match = all(num in passage_text for num in numbers_in_claim) if numbers_in_claim else True

                    conf = overlap_ratio * source.reliability_score
                    if num_match:
                        conf = min(conf * 1.2, 1.0)
                    else:
                        conf *= 0.5  # number mismatch penalty

                    ev = Evidence.create(
                        claim_id=claim.id,
                        source_id=source.id,
                        passage_id=passage.id,
                        quote=passage.text[:200],
                        support_type="direct" if overlap_ratio >= 0.6 and num_match else "indirect",
                        confidence=round(min(conf, 1.0), 3),
                    )
                    matched_evidence.append(ev)

            # Assign status based on evidence count and confidence
            if matched_evidence:
                high_conf = [e for e in matched_evidence if e.confidence >= 0.6]
                if high_conf:
                    claim.status = ClaimStatus.SUPPORTED
                    claim.confidence = max(e.confidence for e in high_conf)
                else:
                    claim.status = ClaimStatus.UNCERTAIN
                    claim.confidence = max(e.confidence for e in matched_evidence)
                claim.supporting_evidence_ids = [e.id for e in matched_evidence]
                collected_evidence.extend(matched_evidence)
            else:
                claim.status = ClaimStatus.UNKNOWN
                claim.confidence = 0.0

            verified_claims.append(claim)

        return verified_claims, collected_evidence
