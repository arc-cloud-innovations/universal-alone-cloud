"""STONE 1.0 Search Result Ranker.
Scores and reranks search candidates using relevance, domain trust, and information density.
"""

from typing import List, Dict, Set
import re
from stone.search.search_provider import SearchResult


class ResultRanker:
    """Reranks search results using domain authority, term overlap, and recency signals."""

    AUTHORITY_DOMAINS: Dict[str, float] = {
        "arxiv.org": 1.5,
        "github.com": 1.4,
        "wikipedia.org": 1.3,
        "nature.com": 1.6,
        "science.org": 1.6,
        "reuters.com": 1.4,
        "bloomberg.com": 1.4,
        "sec.gov": 1.8,
        "ieee.org": 1.5,
        "acm.org": 1.5,
    }

    LOW_QUALITY_DOMAINS: Set[str] = {
        "pinterest.com",
        "quora.com",
        "facebook.com",
        "tiktok.com",
        "instagram.com",
    }

    def score_result(self, result: SearchResult, query_terms: Set[str]) -> float:
        score = 1.0

        # Term overlap in title & snippet
        combined_text = f"{result.title} {result.snippet}".lower()
        matched_terms = sum(1 for term in query_terms if re.search(rf"\b{re.escape(term)}\b", combined_text))
        term_score = (matched_terms / max(len(query_terms), 1)) * 3.0
        score += term_score

        # Domain authority adjustment
        domain = result.domain.lower()
        for auth_domain, boost in self.AUTHORITY_DOMAINS.items():
            if auth_domain in domain:
                score *= boost
                break

        for low_domain in self.LOW_QUALITY_DOMAINS:
            if low_domain in domain:
                score *= 0.4
                break

        # Information density (snippet length bonus up to 250 chars)
        snippet_len = len(result.snippet)
        if snippet_len > 60:
            score += min(snippet_len / 200.0, 1.0)

        # Recency boost
        if result.published_date and any(yr in result.published_date for yr in ["2025", "2026"]):
            score += 0.5

        return score

    def rank(self, results: List[SearchResult], query: str) -> List[SearchResult]:
        if not results:
            return []

        # Tokenize query for overlap
        terms = {w.lower() for w in re.findall(r"\b[a-zA-Z0-9_-]{3,}\b", query)}

        scored: List[tuple[float, SearchResult]] = []
        seen_domains: Dict[str, int] = {}

        for res in results:
            raw_score = self.score_result(res, terms)

            # Diversity penalty: downweight multiple results from same domain
            dom = res.domain.lower()
            domain_count = seen_domains.get(dom, 0)
            if domain_count > 0:
                raw_score *= (0.7 ** domain_count)
            seen_domains[dom] = domain_count + 1

            scored.append((raw_score, res))

        # Sort descending by score
        scored.sort(key=lambda x: x[0], reverse=True)

        ranked: List[SearchResult] = []
        for idx, (_, res) in enumerate(scored, 1):
            res.rank = idx
            ranked.append(res)

        return ranked
