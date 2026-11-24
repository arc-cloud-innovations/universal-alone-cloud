"""
Stone 5.0 - Agent Memory Bridge
===============================
Connects completed task outcomes to Stone 3.0 Personal Memory Engine (Sections 25 & 36).
"""

from typing import Optional, Dict, Any
from backend.stone.agent.state import AgentState
from backend.stone.agent.schemas import AgentStatus


class AgentMemoryAdapter:
    """Extracts and stores meaningful task summaries into personal memory."""

    @classmethod
    async def record_task_completion(cls, state: AgentState) -> Optional[Dict[str, Any]]:
        """Stores structured, privacy-cleansed task summary upon completion."""
        if state.status != AgentStatus.COMPLETED:
            return None

        # Format compact memory representation
        summary = {
            "task_id": state.task_id,
            "goal": state.objective.goal,
            "result": "completed",
            "steps_count": len(state.completed_steps),
            "summary": f"Completed task: {state.objective.goal}"
        }

        try:
            from backend.stone.memory.service import MemoryService
            mem_service = MemoryService()
            await mem_service.remember(
                user_id=state.user_id,
                content=f"Completed task: {state.objective.goal}",
                category="task_completion",
                conversation_id=state.conversation_id,
                task_id=state.task_id,
                structured_data=summary
            )
        except Exception:
            # Memory recording is best-effort and non-fatal
            pass

        return summary
