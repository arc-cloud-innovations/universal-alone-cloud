"""Research Synthesizer for Stone Research Core 1.0 (Section 24).

Synthesizes collected evidence, facts, and source citations into a coherent, structured,
grounded research narrative without hallucinating uncited assertions.
"""
from typing import Dict, List, Optional
from backend.stone.schemas.source import ResearchSource
from backend.stone.schemas.evidence import EvidenceItem, Contradiction
from backend.stone.core.llm_provider import LLMProvider
from backend.stone.synthesis.citation_manager import CitationManager


class ResearchSynthesizer:
    """Combines evidence and source citations into synthesized answers."""

    def __init__(self, llm_provider: Optional[LLMProvider] = None):
        self.llm = llm_provider

    async def synthesize(
        self,
        question: str,
        sources: List[ResearchSource],
        evidence_items: List[EvidenceItem],
        contradictions: List[Contradiction],
        citation_mgr: CitationManager
    ) -> Dict[str, any]:
        """Synthesizes research findings into direct answer, body, and follow-ups."""
        sources_by_id = {s.source_id: s for s in sources}

        # If LLM is available, use prompt synthesis
        if self.llm:
            return await self._llm_synthesis(question, sources, evidence_items, contradictions, citation_mgr)

        # Deterministic grounded synthesis
        return self._rule_based_synthesis(question, sources, evidence_items, contradictions, citation_mgr)

    def _rule_based_synthesis(
        self,
        question: str,
        sources: List[ResearchSource],
        evidence_items: List[EvidenceItem],
        contradictions: List[Contradiction],
        citation_mgr: CitationManager
    ) -> Dict[str, any]:
        if not evidence_items:
            return {
                "direct_answer": "No verified evidence could be retrieved to answer this inquiry.",
                "body": "No verified evidence could be retrieved to answer this inquiry.",
                "follow_ups": ["Would you like to broaden the search query?"],
            }

        # Extract top claims
        claims_with_citations: List[str] = []
        seen_claims = set()

        for item in evidence_items:
            clean_c = item.claim.strip()
            if clean_c in seen_claims:
                continue
            seen_claims.add(clean_c)

            marker = citation_mgr.get_citation_marker(item.source_id)
            claims_with_citations.append(f"{clean_c} {marker}".strip())
            if len(claims_with_citations) >= 6:
                break

        direct_answer = claims_with_citations[0] if claims_with_citations else "Research completed."

        body_parts = ["### Key Findings"]
        for c in claims_with_citations:
            body_parts.append(f"- {c}")

        if contradictions:
            body_parts.append("\n### Conflicting Reports")
            for conf in contradictions:
                marker_a = citation_mgr.get_citation_marker(conf.source_a_id)
                marker_b = citation_mgr.get_citation_marker(conf.source_b_id)
                body_parts.append(f"- **Contradiction**: \"{conf.claim_a}\" {marker_a} contradicts \"{conf.claim_b}\" {marker_b}.")

        body = "\n".join(body_parts)

        # Generate contextual follow-ups
        q_lower = question.lower()
        follow_ups = []
        if "ceo" in q_lower or "leadership" in q_lower:
            follow_ups.append("What was the previous leadership history of the organization?")
            follow_ups.append("What key strategic initiatives were announced under this leadership?")
        elif "compare" in q_lower or "vs" in q_lower:
            follow_ups.append("What are the key pricing and market share differences?")
            follow_ups.append("How do developer ecosystem tools compare?")
        else:
            follow_ups.append(f"What are the latest developments regarding {question}?")
            follow_ups.append("Would you like a more detailed breakdown of the technical aspects?")

        return {
            "direct_answer": direct_answer,
            "body": body,
            "follow_ups": follow_ups,
        }

    async def _llm_synthesis(
        self,
        question: str,
        sources: List[ResearchSource],
        evidence_items: List[EvidenceItem],
        contradictions: List[Contradiction],
        citation_mgr: CitationManager
    ) -> Dict[str, any]:
        # Build context prompt with numbered citations
        lines = []
        for s in sources:
            marker = citation_mgr.get_citation_marker(s.source_id)
            lines.append(f"{marker} Source: {s.title} ({s.url})\nContent: {s.clean_text[:500]}\n")

        evidence_text = "\n".join(lines)
        system_prompt = (
            "You are Stone Research Core. Synthesize the provided evidence to answer the user query.\n"
            "CRITICAL: Ground all assertions strictly in the provided sources using citation brackets like [1], [2].\n"
            "Never fabricate citations or sources. If there are contradictions, point them out clearly."
        )
        user_prompt = f"Question: {question}\n\nEvidence:\n{evidence_text}\n\nSynthesize the answer:"

        answer = await self.llm.generate(prompt=user_prompt, system_prompt=system_prompt)
        direct = answer.split("\n\n")[0] if "\n\n" in answer else answer[:200]

        return {
            "direct_answer": direct,
            "body": answer,
            "follow_ups": [
                f"Would you like more details on {question}?",
                "Should we investigate recent news on this topic?"
            ],
        }
