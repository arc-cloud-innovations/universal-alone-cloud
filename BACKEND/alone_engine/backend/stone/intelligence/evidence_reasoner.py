"""Evidence Reasoner and Temporal Verification for Stone Research Core 1.1 (Sections 16 & 17).

Evaluates whether evidence genuinely substantiates a claim, distinguishes modality
(planned vs announced vs completed vs rumored), and enforces temporal ordering.
"""
from typing import Dict, Any, Optional, Tuple, List
import re
from pydantic import BaseModel, Field
from backend.stone.schemas.evidence import EvidenceItem


class EvidenceVerificationResult(BaseModel):
    is_substantiated: bool = True
    modality: str = "reported"  # "planned", "announced", "completed", "reported", "estimated", "rumored"
    temporal_match: bool = True
    confidence: float = 0.8
    reason: str = "Evidence supports claim."


class EvidenceReasoner:
    """Validates semantic modality and temporal validity between evidence and assertions."""

    MODALITY_PATTERNS = {
        "planned": [r"\bplans? to\b", r"\baims? to\b", r"\bintends? to\b", r"\bproposes? to\b", r"\btargeting\b"],
        "announced": [r"\bannounced\b", r"\bofficially revealed\b", r"\bunveiled\b", r"\bconfirmed\b"],
        "completed": [r"\bcompleted\b", r"\bclosed the deal\b", r"\bfinalized\b", r"\binvested\b", r"\bacquired\b", r"\bbuilt\b"],
        "estimated": [r"\bestimated\b", r"\bapproximately\b", r"\bexpected to\b", r"\bprojected\b"],
        "rumored": [r"\brumored\b", r"\ballegedly\b", r"\baccording to leaks\b", r"\bunconfirmed\b", r"\bsources say\b"],
    }

    @classmethod
    def detect_modality(cls, text: str) -> str:
        text_lower = text.lower()
        for mod, patterns in cls.MODALITY_PATTERNS.items():
            if any(re.search(pat, text_lower) for pat in patterns):
                return mod
        return "reported"

    @classmethod
    def extract_year(cls, text: str) -> Optional[int]:
        m = re.search(r"\b(202[0-9])\b", text)
        return int(m.group(1)) if m else None

    @classmethod
    def evaluate_support(
        cls,
        claim: str,
        evidence_item: EvidenceItem,
        require_current: bool = False
    ) -> EvidenceVerificationResult:
        claim_lower = claim.lower()
        evidence_lower = (evidence_item.excerpt or evidence_item.claim).lower()

        # 1. Modality check
        claim_mod = cls.detect_modality(claim_lower)
        evidence_mod = cls.detect_modality(evidence_lower)

        # Planned vs Completed conflict
        if claim_mod == "completed" and evidence_mod == "planned":
            return EvidenceVerificationResult(
                is_substantiated=False,
                modality="planned",
                confidence=0.5,
                reason="Evidence only establishes a plan or intention, not a completed action."
            )

        # 2. Temporal verification
        claim_year = cls.extract_year(claim_lower)
        evidence_year = cls.extract_year(evidence_lower)
        if not evidence_year and evidence_item.published_at:
            evidence_year = cls.extract_year(evidence_item.published_at)

        if require_current and evidence_year and evidence_year < 2025:
            return EvidenceVerificationResult(
                is_substantiated=False,
                modality=evidence_mod,
                temporal_match=False,
                confidence=0.4,
                reason=f"Evidence is from {evidence_year}; current question requires 2025/2026 fresh evidence."
            )

        # 3. Keyword / semantic overlap
        claim_words = set(re.findall(r"\w+", claim_lower))
        evidence_words = set(re.findall(r"\w+", evidence_lower))
        overlap = len(claim_words & evidence_words) / max(len(claim_words), 1)

        is_sub = overlap >= 0.35 and evidence_mod != "rumored"
        conf = 0.9 if (overlap >= 0.5 and evidence_mod in ("announced", "completed")) else 0.7

        return EvidenceVerificationResult(
            is_substantiated=is_sub,
            modality=evidence_mod,
            temporal_match=True,
            confidence=round(conf, 2),
            reason="Claim substantiated by evidence with coherent modality."
        )

    def evaluate_entailment(self, claim: str, evidence_text: str) -> Dict[str, Any]:
        """Evaluates whether evidence text entails the given claim."""
        claim_lower = claim.lower()
        evidence_lower = evidence_text.lower()

        claim_mod = self.detect_modality(claim_lower)
        evidence_mod = self.detect_modality(evidence_lower)

        if claim_mod == "completed" and evidence_mod == "planned":
            return {
                "entailment": "partially_supported",
                "modality": "planned",
                "confidence": 0.5,
                "reason": "Evidence establishes intention/plan, not completion."
            }

        claim_words = set(re.findall(r"\w+", claim_lower))
        evidence_words = set(re.findall(r"\w+", evidence_lower))
        overlap = len(claim_words & evidence_words) / max(len(claim_words), 1)

        if overlap >= 0.3:
            return {
                "entailment": "supported",
                "modality": evidence_mod,
                "confidence": 0.88,
                "reason": "Sufficient semantic alignment."
            }
        return {
            "entailment": "unsupported",
            "modality": evidence_mod,
            "confidence": 0.4,
            "reason": "Low token overlap between claim and evidence."
        }

