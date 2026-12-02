"""Answer Generator for Stone Research Core 1.0 (Section 30).

Assembles the final structured ResearchResponse including citations, claims,
source summaries, uncertainty declarations, and follow-up prompts.
"""
import uuid
from typing import Any, Dict, List
from backend.stone.schemas.answer import ResearchResponse, Citation, SourceSummary
from backend.stone.schemas.source import ResearchSource
from backend.stone.schemas.evidence import EvidenceItem, Contradiction, ClaimNode


class AnswerGenerator:
    """Builds clean, standardized, production-ready research responses."""

    @classmethod
    def generate(
        cls,
        research_id: str,
        question: str,
        synthesized: Dict[str, Any],
        sources: List[ResearchSource],
        evidence_items: List[EvidenceItem],
        claims: List[ClaimNode],
        contradictions: List[Contradiction],
        citations: List[Citation],
        source_summaries: List[SourceSummary],
        confidence: str,
        uncertainties: List[str],
        iterations: int,
        metrics: Dict[str, Any]
    ) -> ResearchResponse:
        direct = synthesized.get("direct_answer", "")
        body = synthesized.get("body", "")
        follow_ups = synthesized.get("follow_ups", [])

        # Format full markdown answer
        full_answer = f"{direct}\n\n{body}".strip()

        claim_dicts = [
            {
                "claim_id": c.claim_id,
                "text": c.text,
                "confidence_level": c.confidence_level,
                "evidence_count": len(c.evidence_ids),
            }
            for c in claims
        ]

        research_summary = {
            "sources_analyzed": len(sources),
            "evidence_items_extracted": len(evidence_items),
            "contradictions_detected": len(contradictions),
            "iterations_performed": iterations,
            **metrics,
        }

        return ResearchResponse(
            research_id=research_id or str(uuid.uuid4()),
            status="completed",
            question=question,
            answer=full_answer,
            research_summary=research_summary,
            claims=claim_dicts,
            citations=citations,
            sources=source_summaries,
            uncertainties=uncertainties,
            follow_up_questions=follow_ups,
            confidence=confidence,
            iterations=iterations,
        )
