"""Analysis submodule: compares past (>24h) vs present (<24h) movements."""

from typing import Any, Dict, List, Optional
from integrations.github.intelligence.rag_memory import SupabaseRAGMemoryEngine


class PastPresentAnalyzer:
    """Synthesizes past vs. present execution patterns and success trends."""

    @staticmethod
    def analyze(
        user_id: str,
        query: str,
        repository_full_name: Optional[str] = None,
    ) -> Dict[str, Any]:
        return SupabaseRAGMemoryEngine.analyze_past_and_present(
            user_id=user_id,
            query=query,
            repository_full_name=repository_full_name,
        )

    @staticmethod
    def format_context(memories: List[Dict[str, Any]]) -> str:
        return SupabaseRAGMemoryEngine.format_rag_context(memories)

