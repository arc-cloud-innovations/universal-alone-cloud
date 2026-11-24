"""
Stone Context Builder & Context Window Intelligence
===================================================
Selects and ranks conversational context, entities, topics, and memory (Section 8).
Prevents overflowing context with irrelevant history.
"""

from typing import Dict, Any, List, Optional
from backend.stone.prompting.schemas import ProjectContext


class ContextBuilder:
    """Selects and ranks the most relevant conversational context items."""

    @classmethod
    def build_context(
        cls,
        text: str,
        active_context: Optional[Dict[str, Any]] = None,
        project_context: Optional[ProjectContext] = None,
        memory_items: Optional[List[Dict[str, Any]]] = None
    ) -> Dict[str, Any]:
        """
        Filters and structures relevant context for prompt construction.
        """
        ctx: Dict[str, Any] = {}
        lower = text.lower()

        # 1. Active entity and topic tracking
        if active_context:
            if active_context.get("current_entity"):
                ctx["current_entity"] = active_context["current_entity"]
            if active_context.get("last_topic"):
                ctx["last_topic"] = active_context["last_topic"]
            if active_context.get("previous_answer"):
                # Include compact preview of previous answer for continuity
                prev = str(active_context["previous_answer"]).strip()
                ctx["previous_answer_summary"] = prev[:250] + ("..." if len(prev) > 250 else "")

        # 2. Project Context (Section 22)
        if project_context:
            ctx["project"] = {
                "name": project_context.name,
                "technology_stack": project_context.technology_stack,
                "architecture": project_context.architecture
            }

        # 3. Relevant Memory items (Section 21)
        if memory_items:
            relevant_mems = []
            for m in memory_items:
                content = m.get("content", "")
                # Select only items that overlap with current text or project
                if any(w in content.lower() for w in lower.split()) or "project" in content.lower():
                    relevant_mems.append(content)
            if relevant_mems:
                ctx["relevant_memories"] = relevant_mems[:3]

        return ctx
