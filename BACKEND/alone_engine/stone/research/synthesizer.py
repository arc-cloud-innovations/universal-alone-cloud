"""STONE 1.0 Evidence-Based Response Synthesizer.
Produces structured, citation-grounded research answers adhering to strict factual integrity.
Classifies findings into SUPPORTED, UNCERTAIN, CONFLICTING, UNKNOWN.
Explicitly flags insufficient evidence when necessary.
"""

from typing import List, Dict, Tuple, Optional
from stone.research.iteration import ResearchState
from stone.evidence.claim import Claim, ClaimStatus
from stone.evidence.citation import CitationManager, Citation


class ResponseSynthesizer:
    """Synthesizes structured research findings with verifiable inline citations."""

    def __init__(self):
        self.citation_manager = CitationManager()

    def synthesize(self, state: ResearchState) -> str:
        question = state.question
        claims = state.claims
        sources = state.sources
        passages = state.passages
        evidence_list = state.evidence
        conflicts = state.conflicts

        # Check for empty sources / zero evidence
        if not sources or not claims:
            return (
                f"### Direct Answer\n"
                f"The available evidence is insufficient to verify the requested information for '{question}'.\n\n"
                f"### Evidence / Important Uncertainty\n"
                f"- No authoritative external evidence could be retrieved or verified.\n"
                f"- Status: UNKNOWN"
            )

        # Build citations
        citations, bib_markdown = self.citation_manager.build_citations(
            claims=claims,
            evidence_list=evidence_list,
            sources=sources,
            passages=passages,
        )

        # Map claims to their source markers
        claim_marker_map: Dict[str, List[str]] = {}
        for cit in citations:
            claim_marker_map.setdefault(cit.claim_id, []).append(cit.marker)

        # Group claims by classification
        supported = [c for c in claims if c.status == ClaimStatus.SUPPORTED]
        uncertain = [c for c in claims if c.status == ClaimStatus.UNCERTAIN]
        conflicting = [c for c in claims if c.status == ClaimStatus.CONFLICTING]
        unknown = [c for c in claims if c.status == ClaimStatus.UNKNOWN]

        # 1. Direct Answer
        if supported:
            # First supported claim with its citation
            prim_c = supported[0]
            markers = " ".join(dict.fromkeys(claim_marker_map.get(prim_c.id, [])))
            direct_ans = f"{prim_c.statement} {markers}".strip()
        elif uncertain:
            prim_c = uncertain[0]
            markers = " ".join(dict.fromkeys(claim_marker_map.get(prim_c.id, [])))
            direct_ans = f"Based on preliminary but unconfirmed findings: {prim_c.statement} {markers}".strip()
        else:
            direct_ans = f"The available evidence is insufficient to establish a verified answer for '{question}'."

        # 2. Key Findings
        key_findings_lines = []
        for c in (supported + uncertain)[:4]:
            markers = " ".join(dict.fromkeys(claim_marker_map.get(c.id, [])))
            key_findings_lines.append(f"- **{c.status.value}**: {c.statement} {markers}".strip())

        # 3. Detailed Explanation
        explanation_lines = []
        explanation_claims = (supported[1:5] if len(supported) > 1 else supported) + uncertain[:2]
        if explanation_claims:
            for c in explanation_claims:
                markers = " ".join(dict.fromkeys(claim_marker_map.get(c.id, [])))
                explanation_lines.append(f"{c.statement} {markers}".strip())
        else:
            explanation_lines.append("Additional contextual details are limited by current source coverage.")

        # 4. Evidence / Important Uncertainty & Conflicts
        uncertainty_lines = []
        if conflicts:
            for conf in conflicts:
                uncertainty_lines.append(f"- **CONFLICTING**: {conf.description} ({conf.resolution})")
        if uncertain:
            for u in uncertain[:2]:
                uncertainty_lines.append(f"- **UNCERTAIN**: {u.statement} (Requires additional primary confirmation)")
        if not conflicts and not uncertain and not unknown:
            uncertainty_lines.append("- All primary claims are verified and supported by retrieved evidence.")
        elif unknown:
            uncertainty_lines.append(f"- **UNKNOWN**: {len(unknown)} sub-facet(s) lacked conclusive verifiable data.")

        # Assemble Final Response
        response_sections = [
            "### Direct Answer",
            direct_ans,
            "\n### Key Findings",
            "\n".join(key_findings_lines) if key_findings_lines else "- No verified key findings.",
            "\n### Detailed Explanation",
            "\n\n".join(explanation_lines),
            "\n### Evidence & Verification Status",
            "\n".join(uncertainty_lines),
        ]

        if bib_markdown:
            response_sections.append(bib_markdown)

        return "\n".join(response_sections)
