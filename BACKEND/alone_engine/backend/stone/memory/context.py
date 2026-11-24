"""Stone 3.0 Memory Context Builder & User Understanding.

Section 12 & 36:
Assembles structured reasoning context for Stone:
- relevant memories
- user profile & preferences (communication, workflow, technology, language)
- active conversation summary & recent turns
- active project context
- active task & research context
Respects memory budget and token boundaries (Section 47).
"""

from __future__ import annotations
from typing import Any, Dict, List, Optional
from .models import (
    Memory,
    MemoryCategory,
    MemoryType,
    UserProfileContext,
    ConversationMessage,
)
from .schemas import MemoryContextBlock
from .repository import MemoryRepository
from .retrieval import MemoryRetrieverService


class MemoryContextBuilder:
    """Builds controlled context for Stone reasoning."""

    def __init__(
        self,
        repository: MemoryRepository,
        retriever: MemoryRetrieverService,
    ):
        self.repository = repository
        self.retriever = retriever

    async def build_context(
        self,
        user_id: str,
        current_query: str,
        conversation_id: Optional[str] = None,
        project_id: Optional[str] = None,
        task_id: Optional[str] = None,
        max_memories: int = 10,
    ) -> MemoryContextBlock:
        # 1. Retrieve relevant memories for the current query
        relevant = await self.retriever.retrieve(
            user_id=user_id,
            query=current_query,
            limit=max_memories,
            project_id=project_id,
        )

        # 2. Build UserProfileContext (Section 36)
        all_active = self.repository.list_memories(user_id=user_id, limit=100)
        profile = self._build_user_profile(user_id, all_active)

        # 3. Conversation Context
        active_conversation: Dict[str, Any] = {}
        if conversation_id:
            recent_msgs = self.repository.get_recent_messages(conversation_id, limit=10)
            summary = self.repository.get_summary(conversation_id)
            active_conversation = {
                "conversation_id": conversation_id,
                "recent_messages_count": len(recent_msgs),
                "summary": summary.summary if summary else None,
                "entities": summary.entities if summary else [],
            }

        # 4. Project Context
        active_project: Dict[str, Any] = {}
        if project_id:
            proj_memories = [
                m.content for m in all_active
                if (m.project_id and m.project_id.lower() == project_id.lower())
                or m.category == MemoryCategory.PROJECT.value
            ]
            active_project = {
                "project_id": project_id,
                "known_facts": proj_memories[:5],
            }

        # 5. Task & Research Context
        active_task: Dict[str, Any] = {}
        if task_id:
            task_memories = [m.content for m in all_active if m.task_id == task_id]
            active_task = {"task_id": task_id, "memories": task_memories}

        research_context = [
            {"id": m.research_id, "findings": m.content}
            for m in all_active
            if m.type == MemoryType.RESEARCH.value
        ][:5]

        # 6. User context lines
        user_context_lines = []
        for pref in profile.communication_preferences:
            user_context_lines.append(f"Preference: {pref}")
        for lang in profile.language_preferences:
            user_context_lines.append(f"Language: {lang}")
        for tech in profile.technology_preferences:
            user_context_lines.append(f"Tech: {tech}")

        return MemoryContextBlock(
            user_context=user_context_lines,
            relevant_memories=relevant,
            active_conversation=active_conversation,
            active_project=active_project,
            active_task=active_task,
            research_context=research_context,
            user_profile=profile,
        )

    def _build_user_profile(
        self, user_id: str, memories: List[Memory]
    ) -> UserProfileContext:
        comm_prefs = []
        lang_prefs = []
        tech_prefs = []
        work_prefs = []
        goals = []
        projects = []

        for m in memories:
            if m.category == MemoryCategory.COMMUNICATION.value:
                comm_prefs.append(m.content)
            elif m.category == MemoryCategory.PREFERENCE.value:
                if "language" in m.content.lower():
                    lang_prefs.append(m.content)
                else:
                    work_prefs.append(m.content)
            elif m.category == MemoryCategory.TECHNOLOGY.value:
                tech_prefs.append(m.content)
            elif m.category == MemoryCategory.GOAL.value:
                goals.append(m.content)
            elif m.category == MemoryCategory.PROJECT.value or m.project_id:
                projects.append({"project": m.project_id or "general", "content": m.content})

        return UserProfileContext(
            user_id=user_id,
            communication_preferences=comm_prefs,
            active_projects=projects[:10],
            long_term_goals=goals,
            technology_preferences=tech_prefs,
            workflow_preferences=work_prefs,
            language_preferences=lang_prefs,
        )
