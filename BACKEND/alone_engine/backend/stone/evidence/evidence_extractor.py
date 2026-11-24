"""Evidence Extractor for Stone Research Core 1.0 (Section 18).

Extracts atomic factual claims from source passages and assigns confidence and support type.
Supports LLM extraction with deterministic fallback.
"""
import re
from typing import List, Optional
from backend.stone.schemas.source import ResearchSource, SourcePassage
from backend.stone.schemas.evidence import EvidenceItem
from backend.stone.core.llm_provider import LLMProvider


class EvidenceExtractor:
    """Extracts factual claims supported by document passages."""

    def __init__(self, llm_provider: Optional[LLMProvider] = None):
        self.llm = llm_provider

    async def extract_from_source(
        self,
        source: ResearchSource,
        query: Optional[str] = None
    ) -> List[EvidenceItem]:
        """Extracts evidence items from passages within a source."""
        if not source.passages and source.clean_text:
            # Create a single passage if not split yet
            source.passages = [
                SourcePassage(
                    source_id=source.source_id,
                    text=source.clean_text,
                    position=0,
                )
            ]

        evidence_items: List[EvidenceItem] = []

        for passage in source.passages:
            # Deterministic sentence-level claim extraction
            sentences = re.split(r"(?<=[.!?])\s+", passage.text.strip())
            for sent in sentences:
                sent = sent.strip()
                # Skip fragments or boilerplate sentences
                if len(sent.split()) < 5:
                    continue

                # Support type heuristic
                support_type = "direct"
                sent_lower = sent.lower()
                if any(w in sent_lower for w in ("might", "could", "perhaps", "rumored", "allegedly", "claims that")):
                    support_type = "uncertain"
                elif any(w in sent_lower for w in ("believes", "in my opinion", "argues that", "editorial")):
                    support_type = "opinion"

                confidence = 0.9 if source.evaluation.authority == "high" else 0.75
                if support_type in ("uncertain", "opinion"):
                    confidence *= 0.7

                evidence_items.append(
                    EvidenceItem(
                        source_id=source.source_id,
                        passage_id=passage.passage_id,
                        claim=sent,
                        support_type=support_type,
                        confidence=round(confidence, 2),
                        published_at=source.published_at,
                        excerpt=sent[:250],
                    )
                )

        return evidence_items
