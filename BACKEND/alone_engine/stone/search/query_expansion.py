"""STONE 1.0 Query Expansion Module.
Expands terms with domain synonyms, technical variations, and contextual keywords.
"""

from typing import List, Dict
import re


class QueryExpander:
    """Expands technical and general research concepts into high-recall search expressions."""

    SYNONYM_MAP: Dict[str, List[str]] = {
        "ai agent": ["autonomous agents", "LLM agents", "AI orchestration", "agentic workflows"],
        "agents": ["autonomous systems", "multi-agent systems", "task agents"],
        "revenue": ["earnings", "annual revenue", "financial report", "fiscal income", "ARR"],
        "architecture": ["system design", "technical structure", "model implementation"],
        "benchmark": ["performance metrics", "evaluation leaderboard", "accuracy score"],
        "transformer": ["decoder-only model", "attention mechanism", "neural architecture"],
        "tokenizer": ["byte-pair encoding", "vocabulary tokenization", "subword encoding"],
    }

    def expand(self, text: str) -> List[str]:
        """Generate expanded variations of input search phrases."""
        variations = [text]
        lower_text = text.lower()

        for term, synonyms in self.SYNONYM_MAP.items():
            if term in lower_text:
                for syn in synonyms:
                    variations.append(re.sub(rf"\b{re.escape(term)}\b", syn, text, flags=re.IGNORECASE))

        return list(dict.fromkeys(variations))
