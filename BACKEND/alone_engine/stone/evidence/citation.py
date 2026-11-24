"""STONE 1.0 Citation Management Engine.
Manages verifiable inline citation markers and bibliography generation.
Never creates fake sources or fabricated URLs.
"""

from dataclasses import dataclass
from typing import List, Dict, Optional, Tuple
from stone.evidence.source import Source
from stone.evidence.passage import Passage
from stone.evidence.claim import Claim
from stone.evidence.evidence import Evidence


@dataclass
class Citation:
    citation_id: str
    claim_id: str
    source_id: str
    passage_id: str
    url: str
    title: str
    author: Optional[str] = None
    publication_date: Optional[str] = None
    marker: str = "[1]"


class CitationManager:
    """Produces verified citations strictly tied to retrieved web sources."""

    def build_citations(
        self,
        claims: List[Claim],
        evidence_list: List[Evidence],
        sources: Dict[str, Source],
        passages: Dict[str, Passage],
    ) -> Tuple[List[Citation], str]:
        citations: List[Citation] = []
        source_marker_map: Dict[str, str] = {}
        marker_counter = 1

        evidence_by_claim: Dict[str, List[Evidence]] = {}
        for ev in evidence_list:
            evidence_by_claim.setdefault(ev.claim_id, []).append(ev)

        for claim in claims:
            evs = evidence_by_claim.get(claim.id, [])
            for ev in evs:
                source = sources.get(ev.source_id)
                if not source or not source.url:
                    continue

                if source.id not in source_marker_map:
                    source_marker_map[source.id] = f"[{marker_counter}]"
                    marker_counter += 1

                marker = source_marker_map[source.id]
                cit = Citation(
                    citation_id=f"cit_{len(citations) + 1}",
                    claim_id=claim.id,
                    source_id=source.id,
                    passage_id=ev.passage_id,
                    url=source.url,
                    title=source.title,
                    author=source.author,
                    publication_date=source.publication_date,
                    marker=marker,
                )
                citations.append(cit)

        # Build bibliography markdown
        lines = ["\n### Sources & Citations\n"]
        # Invert source_marker_map by marker number
        sorted_sources = sorted(
            source_marker_map.items(),
            key=lambda x: int(x[1].strip("[]")),
        )

        for src_id, marker in sorted_sources:
            src = sources[src_id]
            date_str = f" ({src.publication_date})" if src.publication_date else ""
            lines.append(f"{marker} [{src.title}]({src.url}){date_str} — *{src.domain}*")

        bib_markdown = "\n".join(lines) if sorted_sources else ""
        return citations, bib_markdown
