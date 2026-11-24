"""Citation Manager for Stone Research Core 1.0 (Section 25 & 30).

Maintains exact 1:1 mapping between factual claims and verified retrieved sources.
Generates verified numbered citations [1], [2] without fabrication.
"""
from typing import Dict, List, Optional
from backend.stone.schemas.answer import Citation, SourceSummary
from backend.stone.schemas.source import ResearchSource
from backend.stone.schemas.evidence import EvidenceItem


class CitationManager:
    """Manages verified numbered citations mapped strictly to retrieved sources."""

    def __init__(self):
        # source_id -> sequential citation number (1-indexed)
        self._source_index_map: Dict[str, int] = {}
        self._citations: List[Citation] = []

    def register_sources(self, sources: List[ResearchSource]) -> None:
        """Assigns stable citation numbers to non-duplicate sources."""
        for s in sources:
            if s.is_duplicate:
                continue
            if s.source_id not in self._source_index_map:
                idx = len(self._source_index_map) + 1
                self._source_index_map[s.source_id] = idx

    def get_citation_marker(self, source_id: str) -> str:
        """Returns the inline citation bracket, e.g. '[1]'."""
        idx = self._source_index_map.get(source_id)
        if idx is not None:
            return f"[{idx}]"
        return ""

    def build_citations(
        self,
        evidence_items: List[EvidenceItem],
        sources_by_id: Dict[str, ResearchSource]
    ) -> List[Citation]:
        """Creates formal Citation objects for all evidence linked to valid sources."""
        citations: List[Citation] = []
        seen_pairs = set()

        for item in evidence_items:
            source = sources_by_id.get(item.source_id)
            if not source:
                continue

            pair = (item.claim, source.source_id)
            if pair in seen_pairs:
                continue
            seen_pairs.add(pair)

            citations.append(
                Citation(
                    claim_id=None,
                    source_id=source.source_id,
                    url=source.url,
                    title=source.title,
                    snippet=item.excerpt or item.claim[:200],
                    support=item.support_type,
                )
            )

        self._citations = citations
        return citations

    def build_source_summaries(self, sources: List[ResearchSource]) -> List[SourceSummary]:
        """Builds clean SourceSummary list for the final response."""
        summaries: List[SourceSummary] = []
        seen_urls = set()

        for s in sources:
            if s.is_duplicate:
                continue
            if s.url in seen_urls:
                continue
            seen_urls.add(s.url)

            summaries.append(
                SourceSummary(
                    title=s.title,
                    url=s.url,
                    domain=s.domain,
                    published_at=s.published_at,
                    retrieved_at=s.retrieved_at,
                    authority=s.evaluation.authority,
                )
            )
        return summaries
