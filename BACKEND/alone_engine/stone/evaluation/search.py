"""STONE 1.0 Search Evaluation Module.
Measures search retrieval relevance, query quality, and mean reciprocal rank (MRR).
"""

from typing import List, Dict, Any, Set
import re
from stone.search.search_provider import SearchResult


class SearchEvaluator:
    """Evaluates search retrieval quality and term coverage."""

    def evaluate_results(self, query: str, results: List[SearchResult]) -> Dict[str, float]:
        if not results:
            return {"results_count": 0, "relevance_score": 0.0, "mrr": 0.0, "domain_diversity": 0.0}

        query_terms = {w.lower() for w in re.findall(r"\b[a-zA-Z0-9_-]{3,}\b", query)}
        relevant_ranks = []
        unique_domains: Set[str] = set()

        for idx, res in enumerate(results, 1):
            if res.domain:
                unique_domains.add(res.domain)

            combined = f"{res.title} {res.snippet}".lower()
            overlap = sum(1 for t in query_terms if t in combined)
            if overlap >= min(len(query_terms), 2):
                relevant_ranks.append(idx)

        mrr = (1.0 / relevant_ranks[0]) if relevant_ranks else 0.0
        relevance_score = len(relevant_ranks) / len(results)
        diversity = len(unique_domains) / len(results)

        return {
            "results_count": len(results),
            "relevance_score": round(relevance_score, 4),
            "mrr": round(mrr, 4),
            "domain_diversity": round(diversity, 4),
        }
