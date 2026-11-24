"""Stone 3.0 Memory Service Facade.

Section 28:
Core high-level service providing public memory operations:
- remember()
- retrieve()
- search()
- update()
- forget()
- summarize()
- classify()
- detect_conflicts()
"""

from __future__ import annotations
import uuid
from typing import Any, Dict, List, Optional, Tuple
from .models import (
    Memory,
    MemoryCategory,
    MemorySource,
    MemoryStatus,
    MemoryType,
    UserProfileContext,
)
from .schemas import (
    MemoryContextBlock,
    MemoryCreateRequest,
    MemorySearchFilters,
    MemoryUpdateRequest,
)
from .repository import MemoryRepository
from .retrieval import MemoryRetrieverService
from .context import MemoryContextBuilder
from .classifier import MemoryClassifier
from .conflict import MemoryConflictDetector
from .updater import MemoryUpdater
from .deletion import MemoryDeletionManager
from .summarizer import ConversationSummarizer
from .privacy import MemoryPrivacyGuard
from .importance import MemoryImportanceScorer
from .permissions import MemoryPermissionGuard
from .embeddings import EmbeddingProvider, LocalDeterministicEmbeddingProvider


class MemoryService:
    """Master service coordinating all Stone 3.0 memory operations."""

    def __init__(
        self,
        repository: Optional[MemoryRepository] = None,
        embedding_provider: Optional[EmbeddingProvider] = None,
    ):
        self.repository = repository or MemoryRepository()
        self.embedding_provider = (
            embedding_provider or LocalDeterministicEmbeddingProvider()
        )
        self.retriever = MemoryRetrieverService(
            self.repository, self.embedding_provider
        )
        self.context_builder = MemoryContextBuilder(
            self.repository, self.retriever
        )
        self.updater = MemoryUpdater(self.repository)
        self.deletion_manager = MemoryDeletionManager(self.repository)
        self.summarizer = ConversationSummarizer(self.repository)

    async def remember(
        self,
        user_id: str,
        content: str,
        memory_type: Optional[str] = None,
        category: Optional[str] = None,
        importance: Optional[float] = None,
        confidence: float = 1.0,
        source: str = MemorySource.EXPLICIT_USER.value,
        project_id: Optional[str] = None,
        conversation_id: Optional[str] = None,
        task_id: Optional[str] = None,
        research_id: Optional[str] = None,
        structured_data: Optional[Dict[str, Any]] = None,
    ) -> Memory:
        """Section 9 & 28: Explicitly record or create a new memory."""
        # 1. Privacy & safety check
        safe, reason = MemoryPrivacyGuard.check_memory_safety(content, source)
        if not safe:
            raise ValueError(f"Memory safety rejection: {reason}")

        sanitized = MemoryPrivacyGuard.sanitize_content(content)

        # 2. Classification
        if not memory_type or not category:
            inferred_type, inferred_cat, _ = MemoryClassifier.classify(sanitized)
            memory_type = memory_type or inferred_type
            category = category or inferred_cat

        # 3. Importance
        if importance is None:
            importance = MemoryImportanceScorer.calculate_importance(
                sanitized, category, source=source, is_explicit=(source == MemorySource.EXPLICIT_USER.value)
            )

        # 4. Check for duplicate or conflicting memories
        superseded_ids, duplicate = self.updater.apply_update_or_conflict(
            candidate_content=sanitized,
            candidate_category=category,
            user_id=user_id,
            source=source,
        )

        if duplicate:
            return duplicate

        # 5. Create new Memory record
        memory_id = f"mem_{uuid.uuid4().hex[:12]}"
        mem = Memory(
            id=memory_id,
            user_id=user_id,
            type=memory_type,
            category=category,
            content=sanitized,
            structured_data=structured_data or {},
            importance=importance,
            confidence=confidence,
            source=source,
            project_id=project_id,
            conversation_id=conversation_id,
            task_id=task_id,
            research_id=research_id,
        )

        created = self.repository.create_memory(mem)

        # 6. Generate and save embedding asynchronously
        try:
            vec = await self.embedding_provider.embed(sanitized)
            self.repository.save_embedding(memory_id, vec)
        except Exception:
            pass  # Keyword search fallback will handle retrieval

        return created

    async def retrieve(
        self,
        user_id: str,
        query: str,
        limit: int = 10,
        filters: Optional[MemorySearchFilters] = None,
        project_id: Optional[str] = None,
    ) -> List[Memory]:
        """Section 10 & 11: Hybrid retrieval."""
        return await self.retriever.retrieve(
            user_id=user_id,
            query=query,
            limit=limit,
            filters=filters,
            project_id=project_id,
        )

    async def get_context(
        self,
        user_id: str,
        query: str,
        conversation_id: Optional[str] = None,
        project_id: Optional[str] = None,
        task_id: Optional[str] = None,
    ) -> MemoryContextBlock:
        """Section 12: Build controlled context for reasoning."""
        return await self.context_builder.build_context(
            user_id=user_id,
            current_query=query,
            conversation_id=conversation_id,
            project_id=project_id,
            task_id=task_id,
        )

    def search(
        self,
        user_id: str,
        filters: Optional[MemorySearchFilters] = None,
        limit: int = 50,
        offset: int = 0,
    ) -> List[Memory]:
        """Section 23: Metadata-filtered search."""
        active_filters = filters or MemorySearchFilters(status="active")
        return self.repository.list_memories(
            user_id=user_id, filters=active_filters, limit=limit, offset=offset
        )

    def get_memory(self, memory_id: str, user_id: str) -> Optional[Memory]:
        mem = self.repository.get_memory(memory_id)
        if not mem:
            return None
        MemoryPermissionGuard.verify_user_access(mem, user_id)
        return mem

    def update(
        self,
        memory_id: str,
        user_id: str,
        req: MemoryUpdateRequest,
    ) -> Optional[Memory]:
        """Section 24: Controlled memory update."""
        mem = self.get_memory(memory_id, user_id=user_id)
        if not mem:
            return None

        if req.content is not None:
            safe, _ = MemoryPrivacyGuard.check_memory_safety(req.content, "update")
            if not safe:
                raise ValueError("Updated content failed safety check")
            mem.content = MemoryPrivacyGuard.sanitize_content(req.content)

        if req.category is not None:
            mem.category = req.category
        if req.importance is not None:
            mem.importance = req.importance
        if req.confidence is not None:
            mem.confidence = req.confidence
        if req.structured_data is not None:
            mem.structured_data = req.structured_data
        if req.status is not None:
            mem.status = req.status

        updated = self.repository.update_memory(
            mem, change_source=req.change_source or "api_patch"
        )
        return updated

    def forget(
        self,
        user_id: str,
        target: str,
        project_id: Optional[str] = None,
    ) -> Tuple[int, List[str], str]:
        """Section 25: Scoped natural-language forgetting."""
        return self.deletion_manager.forget_scoped(
            user_id=user_id, target=target, project_id=project_id
        )

    def delete_by_id(self, memory_id: str, user_id: str) -> bool:
        """Section 25: Direct deletion."""
        mem = self.repository.get_memory(memory_id)
        if not mem:
            return False
        MemoryPermissionGuard.verify_user_access(mem, user_id)
        return self.deletion_manager.delete_by_id(memory_id=memory_id, user_id=user_id)
