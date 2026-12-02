"""
ALONE Source Intelligence & Reliability Evaluator.
Cognitive Core AKAI: Classifies sources into authoritative truth tiers.
"""

from __future__ import annotations

import re
from typing import Dict, List, Optional
from urllib.parse import urlparse

from .models import SourceCitation, SourceReliabilityTier


class SourceIntelligence:
    """Evaluates the authority, provenance, and credibility of research sources."""

    TIER_1_DOMAINS = (
        "wikipedia.org", "wikimedia.org", "sec.gov", "who.int", "gov.in",
        "nih.gov", "loc.gov", "britannica.com", "reuters.com", "bloomberg.com",
        "apnews.com", "afp.com", "nature.com", "science.org", "ieee.org",
        "github.com", "w3.org", "python.org", "mozilla.org", "developer.android.com",
    )

    TIER_2_DOMAINS = (
        "techcrunch.com", "theverge.com", "arstechnica.com", "wired.com",
        "wsj.com", "ft.com", "nytimes.com", "economictimes.indiatimes.com",
        "businessinsider.com", "forbes.com", "fortune.com", "zdnet.com",
        "cnet.com", "engadget.com", "venturebeat.com", "bbc.com", "theguardian.com",
    )

    TIER_3_DOMAINS = (
        "medium.com", "substack.com", "dev.to", "hashnode.com", "news.google.com",
    )

    @classmethod
    def evaluate_source(
        cls,
        source_name: str,
        url: str,
        retrieved_at: str,
        snippet: str = "",
        publish_date: Optional[str] = None,
        author: Optional[str] = None,
    ) -> SourceCitation:
        """Assigns an authoritative reliability tier and constructs a verified citation."""
        domain = ""
        if url:
            try:
                parsed = urlparse(url)
                domain = (parsed.netloc or "").lower().replace("www.", "")
            except Exception:
                domain = ""

        # Tier classification
        tier = SourceReliabilityTier.TIER_3_SECONDARY
        if any(d in domain for d in cls.TIER_1_DOMAINS) or "wikipedia" in source_name.lower():
            tier = SourceReliabilityTier.TIER_1_PRIMARY
        elif any(d in domain for d in cls.TIER_2_DOMAINS) or "duckduckgo" in source_name.lower():
            tier = SourceReliabilityTier.TIER_2_AUTHORITATIVE
        elif any(d in domain for d in cls.TIER_3_DOMAINS):
            tier = SourceReliabilityTier.TIER_3_SECONDARY
        elif not url or url.startswith("local:"):
            tier = SourceReliabilityTier.TIER_1_PRIMARY  # Authoritative local verified cache

        return SourceCitation(
            source_name=source_name,
            url=url,
            tier=tier,
            retrieved_at=retrieved_at,
            snippet=snippet[:500],
            author=author,
            publish_date=publish_date,
        )

    @classmethod
    def calculate_source_authority_score(cls, citations: List[SourceCitation]) -> float:
        """Returns aggregate authority score from 0.0 to 1.0 based on citation tiers."""
        if not citations:
            return 0.4  # Neutral baseline
        score = 0.0
        for c in citations:
            if c.tier == SourceReliabilityTier.TIER_1_PRIMARY:
                score += 0.5
            elif c.tier == SourceReliabilityTier.TIER_2_AUTHORITATIVE:
                score += 0.35
            elif c.tier == SourceReliabilityTier.TIER_3_SECONDARY:
                score += 0.2
            else:
                score += 0.1
        return min(1.0, max(0.1, score))
