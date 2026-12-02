"""STONE 1.0 Evidence and Claim Extractor.
Extracts verifiable factual claims and discrete passages from web documents.
"""

from typing import List, Tuple
import re
from stone.research.reader import WebDocument
from stone.evidence.source import Source
from stone.evidence.passage import Passage
from stone.evidence.claim import Claim, ClaimStatus


class EvidenceExtractor:
    """Extracts atomic factual claims and supporting passages from ingested documents."""

    def extract(self, doc: WebDocument, source: Source, topic: str) -> Tuple[List[Passage], List[Claim]]:
        passages: List[Passage] = []
        claims: List[Claim] = []

        if not doc.text or doc.error:
            return passages, claims

        # Split text into candidate paragraphs and sentences
        raw_paragraphs = [p.strip() for p in doc.text.split("\n\n") if len(p.strip()) > 60]

        for p_idx, para in enumerate(raw_paragraphs[:25]):
            pas = Passage.create(
                source_id=source.id,
                text=para[:1000],
                section_heading=doc.headings[p_idx] if p_idx < len(doc.headings) else None,
                char_start=0,
                char_end=len(para),
                relevance_score=1.0,
            )
            passages.append(pas)

            # Extract factual sentences containing numbers, dates, or defined assertions
            sentences = re.split(r"(?<=[.!?])\s+", para)
            for s in sentences:
                s_clean = s.strip()
                if len(s_clean) < 30 or len(s_clean) > 280:
                    continue

                # Heuristic: Contains factual markers (digits, percentages, currency, technical nouns)
                has_number = bool(re.search(r"\b\d+(?:\.\d+)?%?\b", s_clean))
                has_key_verb = bool(re.search(r"\b(is|are|was|were|developed|achieved|reported|reached|features|uses|supports)\b", s_clean, re.I))

                if has_number or has_key_verb:
                    clm = Claim.create(
                        statement=s_clean,
                        topic=topic,
                        status=ClaimStatus.UNVERIFIED,
                        confidence=0.6 if has_number else 0.5,
                    )
                    claims.append(clm)

        return passages, claims
