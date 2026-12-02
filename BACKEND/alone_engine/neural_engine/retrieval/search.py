"""Vector Retrieval submodule: cosine similarity + timestamp-filtered history search."""

from typing import Any, Dict, List, Optional
from integrations.github.intelligence.rag_memory import SupabaseRAGMemoryEngine


class VectorRetriever:
    """Retrieves relevant past and present movement memories from Supabase."""

    @staticmethod
    def ingest(
        user_id: str,
        action_name: str,
        content: str,
        repository_full_name: Optional[str] = None,
        category: str = "MOVEMENT",
        success_score: float = 1.0,
        metadata: Optional[Dict[str, Any]] = None,
    ) -> Dict[str, Any]:
        return SupabaseRAGMemoryEngine.ingest_movement(
            user_id=user_id,
            action_name=action_name,
            content=content,
            repository_full_name=repository_full_name,
            category=category,
            success_score=success_score,
            metadata=metadata,
        )

    @staticmethod
    def search(
        user_id: str,
        query: str,
        repository_full_name: Optional[str] = None,
        since_iso: Optional[str] = None,
        until_iso: Optional[str] = None,
        top_k: int = 5,
    ) -> List[Dict[str, Any]]:
        return SupabaseRAGMemoryEngine.retrieve_relevant_history(
            user_id=user_id,
            query=query,
            repository_full_name=repository_full_name,
            since_iso=since_iso,
            until_iso=until_iso,
            top_k=top_k,
        )

