"""Stone 3.0 Memory Retrieval Engine.

Section 10 & 11:
Implements hybrid retrieval (keyword + vector + metadata)
with automatic fallback to keyword search if embedding provider fails,
strict user isolation, and composite ranking.
"""

from __future__ import annotations
import logging
from typing import Dict, List, Optional, Set
from .models import Memory
from .schemas import MemorySearchFilters
from .repository import MemoryRepository
from .embeddings import EmbeddingProvider, LocalDeterministicEmbeddingProvider
from .index import MemoryIndex
from .ranking import MemoryRanker
from .decay import MemoryDecayManager
from .permissions import MemoryPermissionGuard

logger = logging.getLogger(__name__)


class MemoryRetrieverService:
    """Coordinates hybrid vector and keyword retrieval across active memories."""

    def __init__(
        self,
        repository: MemoryRepository,
        embedding_provider: Optional[EmbeddingProvider] = None,
    ):
        self.repository = repository
        self.embedding_provider = (
            embedding_provider or LocalDeterministicEmbeddingProvider()
        )
        self.index = MemoryIndex()
        self.decay_manager = MemoryDecayManager(repository)

    async def retrieve(
        self,
        user_id: str,
        query: str,
        limit: int = 10,
        filters: Optional[MemorySearchFilters] = None,
        project_id: Optional[str] = None,
    ) -> List[Memory]:
        """Perform hybrid retrieval of memories relevant to query."""
        if not query or not query.strip():
            # If query is empty, return top important memories
            return self.repository.list_memories(user_id=user_id, filters=filters, limit=limit)

        # 1. Fetch active candidates for this user from DB with filters
        candidates = self.repository.list_memories(
            user_id=user_id, filters=filters, limit=200
        )
        if not candidates:
            return []

        candidate_ids: Set[str] = {m.id for m in candidates}
        candidate_map: Dict[str, Memory] = {m.id: m for m in candidates}

        # 2. Build index for lexical matching
        for mem in candidates:
            self.index.index_memory(mem.id, mem.content)

        keyword_results = self.index.keyword_search(query, candidate_ids)
        keyword_scores: Dict[str, float] = dict(keyword_results)

        # 3. Vector embedding matching
        vector_scores: Dict[str, float] = {}
        try:
            query_vector = await self.embedding_provider.embed(query)
            user_vectors = self.repository.get_embeddings_for_user(user_id)
            if user_vectors:
                v_results = self.index.vector_search(
                    query_vector=query_vector,
                    memory_vectors=user_vectors,
                    candidate_ids=candidate_ids,
                )
                vector_scores = dict(v_results)
        except Exception as e:
            logger.warning(
                f"Embedding matching failed, falling back to keyword search: {e}"
            )
            vector_scores = {}

        # 4. Rank using multi-factor hybrid scoring
        ranked = MemoryRanker.rank_memories(
            memories=candidates,
            query=query,
            vector_scores=vector_scores,
            keyword_scores=keyword_scores,
            active_project_id=project_id,
            limit=limit,
        )

        # 5. Reinforce accessed memories & verify user isolation
        for mem in ranked:
            MemoryPermissionGuard.verify_user_access(mem, user_id)
            self.decay_manager.reinforce_memory(mem, query=query)

        return ranked
