"""Source Evaluator for Stone Research Core 1.0 (Section 8).

Evaluates retrieved sources across 4 key dimensions:
- Authority (high, medium, low)
- Relevance (high, medium, low)
- Recency (fresh, recent, older, unknown)
- Directness (direct, secondary, opinion)
and classifies the source category.
"""
from typing import List, Optional
from urllib.parse import urlparse
from backend.stone.schemas.source import SourceEvaluation

HIGH_AUTHORITY_DOMAINS = {
    "gov", "edu", "mil",
    "blog.google", "abc.xyz", "apple.com", "microsoft.com",
    "reuters.com", "apnews.com", "bloomberg.com", "nature.com",
    "science.org", "nih.gov", "cdc.gov", "who.int"
}

MEDIUM_AUTHORITY_DOMAINS = {
    "wikipedia.org", "theverge.com", "techcrunch.com", "arstechnica.com",
    "wired.com", "nytimes.com", "wsj.com", "bbc.com", "bbc.co.uk",
    "github.com", "stackoverflow.com"
}


class SourceEvaluator:
    """Evaluates authority, relevance, recency, and directness of sources."""

    @classmethod
    def evaluate(
        cls,
        url: str,
        title: str,
        clean_text: str,
        published_at: Optional[str] = None,
        query_entities: Optional[List[str]] = None
    ) -> SourceEvaluation:
        parsed = urlparse(url)
        domain = (parsed.netloc or "").lower()
        if domain.startswith("www."):
            domain = domain[4:]

        tld = domain.split(".")[-1] if "." in domain else ""

        # 1. Authority
        authority = "low"
        category = "secondary"

        if tld in ("gov", "edu", "mil") or any(domain == d or domain.endswith("." + d) for d in HIGH_AUTHORITY_DOMAINS):
            authority = "high"
            if tld in ("gov", "mil"):
                category = "official"
            elif tld == "edu":
                category = "academic"
            elif any(k in domain for k in ("reuters", "apnews", "bloomberg")):
                category = "reputable_news"
            else:
                category = "official"
        elif any(domain == d or domain.endswith("." + d) for d in MEDIUM_AUTHORITY_DOMAINS):
            authority = "medium"
            if "wikipedia.org" in domain:
                category = "encyclopedic"
            elif any(k in domain for k in ("theverge", "techcrunch", "arstechnica", "wired", "nytimes", "wsj", "bbc")):
                category = "reputable_news"
            else:
                category = "secondary"
        else:
            authority = "medium" if len(clean_text) > 400 else "low"
            category = "blog" if "blog" in domain else "secondary"

        # 2. Relevance
        relevance = "medium"
        combined_text = (title + " " + clean_text[:1000]).lower()
        if query_entities:
            matched_entities = sum(1 for e in query_entities if e.lower() in combined_text)
            if matched_entities == len(query_entities) and len(query_entities) > 0:
                relevance = "high"
            elif matched_entities > 0:
                relevance = "medium"
            else:
                relevance = "low"
        else:
            relevance = "high" if len(clean_text) > 300 else "medium"

        # 3. Recency
        recency = "medium"
        if published_at:
            if any(yr in published_at for yr in ("2026", "2025")):
                recency = "fresh"
            elif any(yr in published_at for yr in ("2024", "2023")):
                recency = "recent"
            else:
                recency = "older"
        else:
            recency = "unknown"

        # 4. Directness
        directness = "direct" if category in ("official", "academic") else "secondary"

        return SourceEvaluation(
            authority=authority,
            relevance=relevance,
            recency=recency,
            directness=directness,
            category=category,
        )
