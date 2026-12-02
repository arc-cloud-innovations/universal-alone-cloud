"""Stone 3.0 Memory Manager.

Section 29:
Coordinates the conversational memory extraction and persistence lifecycle:
- turn recording
- candidate extraction
- safety validation
- classification & scoring
- deduplication & conflict resolution
- automatic persistence of high-value insights
- conversation summarization
"""

from __future__ import annotations
import logging
from typing import List, Optional
from .models import Memory, ConversationMessage, MemorySource
from .service import MemoryService
from .extractor import MemoryExtractor
from .builtin.conversation import ConversationMemoryHandler

logger = logging.getLogger(__name__)


class MemoryManager:
    """End-to-end memory pipeline orchestrator."""

    def __init__(self, service: Optional[MemoryService] = None):
        self.service = service or MemoryService()
        self.conv_handler = ConversationMemoryHandler(self.service.repository)

    async def process_turn(
        self,
        user_id: str,
        conversation_id: str,
        role: str,
        content: str,
        project_id: Optional[str] = None,
        task_id: Optional[str] = None,
    ) -> List[Memory]:
        """Record turn and extract/persist any candidate long-term memories."""
        # 1. Record conversation turn
        self.conv_handler.record_turn(
            conversation_id=conversation_id,
            user_id=user_id,
            role=role,
            content=content,
            metadata={"project_id": project_id, "task_id": task_id},
        )

        persisted: List[Memory] = []

        # Only extract from user role
        if role != "user":
            return persisted

        # 2. Extract memory candidates
        candidates = MemoryExtractor.extract_candidates(
            message=content,
            role=role,
            conversation_id=conversation_id,
            project_id=project_id,
            source=MemorySource.CONVERSATION.value,
        )

        # 3. Process each candidate
        for cand in candidates:
            # Policy: Only persist high-confidence, high-importance facts or explicit statements
            if cand.importance >= 0.75 or cand.source == MemorySource.EXPLICIT_USER.value:
                try:
                    mem = await self.service.remember(
                        user_id=user_id,
                        content=cand.content,
                        memory_type=cand.type,
                        category=cand.category,
                        importance=cand.importance,
                        confidence=cand.confidence,
                        source=cand.source,
                        project_id=cand.project_id,
                        conversation_id=conversation_id,
                        task_id=task_id,
                        structured_data=cand.structured_data,
                    )
                    persisted.append(mem)
                except Exception as e:
                    logger.warning(f"Could not persist candidate memory: {e}")

        # 4. Check if conversation needs summarization (> 20 turns)
        all_msgs = self.service.repository.get_recent_messages(conversation_id, limit=50)
        if len(all_msgs) >= 20:
            try:
                self.service.summarizer.summarize_conversation(
                    conversation_id=conversation_id,
                    user_id=user_id,
                    messages=all_msgs,
                )
            except Exception as e:
                logger.warning(f"Summarization error: {e}")

        return persisted
