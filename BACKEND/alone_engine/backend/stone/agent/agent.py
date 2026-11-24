"""
Stone 5.0 - Autonomous Agent Orchestrator
=========================================
Central coordinator managing autonomous task lifecycle, pause/resume, cancellations,
goal switching, confirmations, and event retrieval (Sections 19, 30, 31, 34, 48).
"""

from typing import Dict, Any, Optional, List
from datetime import datetime, timezone
import uuid

from backend.stone.agent.schemas import (
    CreateAgentTaskRequest, AgentStatus, AutonomyLevel, AgentTaskResponse, ConfirmTaskRequest
)
from backend.stone.agent.objectives import ObjectiveEngine
from backend.stone.agent.state import AgentState
from backend.stone.agent.loop import StoneAgentLoop
from backend.stone.agent.confirmation import ConfirmationManager


class StoneAutonomousAgent:
    """Master orchestrator for autonomous tasks."""

    def __init__(self):
        self.loop = StoneAgentLoop()
        self.tasks: Dict[str, AgentState] = {}
        self.active_task_for_user: Dict[str, str] = {}

    def create_task(self, request: CreateAgentTaskRequest) -> AgentState:
        """Parses objective and creates a new task state."""
        objective = ObjectiveEngine.analyze(request.goal, request.context)
        task_id = f"task_{uuid.uuid4().hex[:10]}"

        state = AgentState(
            task_id=task_id,
            user_id=request.user_id,
            conversation_id=request.conversation_id,
            objective=objective,
            status=AgentStatus.CREATED,
            autonomy_level=request.autonomy_level
        )
        self.tasks[task_id] = state
        self.active_task_for_user[request.user_id] = task_id
        return state

    async def execute_task(self, state_or_task_id: Any) -> AgentState:
        """Executes the task through the StoneAgentLoop."""
        if isinstance(state_or_task_id, str):
            state = self.tasks.get(state_or_task_id)
            if not state:
                raise ValueError(f"Task '{state_or_task_id}' not found.")
        else:
            state = state_or_task_id

        return await self.loop.run(state)

    def pause_task(self, task_id: str) -> AgentState:
        """Pauses an executing task (Section 19)."""
        state = self.tasks.get(task_id)
        if not state:
            raise ValueError(f"Task '{task_id}' not found.")
        if not state.is_finished:
            state.status = AgentStatus.PAUSED
            state.add_event("agent.paused", "Task paused by user.")
        return state

    async def resume_task(self, task_id: str) -> AgentState:
        """Resumes a paused task (Section 19)."""
        state = self.tasks.get(task_id)
        if not state:
            raise ValueError(f"Task '{task_id}' not found.")
        if state.status == AgentStatus.PAUSED:
            state.status = AgentStatus.EXECUTING
            state.add_event("agent.resumed", "Task resumed by user.")
            return await self.loop.run(state)
        return state

    def cancel_task(self, task_id: str) -> AgentState:
        """Cancels an active task immediately (Section 30)."""
        state = self.tasks.get(task_id)
        if not state:
            raise ValueError(f"Task '{task_id}' not found.")
        state.status = AgentStatus.CANCELLED
        state.final_answer = "Task cancelled by user instruction."
        state.add_event("agent.cancelled", "Task cancelled by user instruction.")
        return state

    async def confirm_task(self, task_id: str, confirmed: bool, feedback: Optional[str] = None) -> AgentState:
        """Applies user confirmation to a waiting task and continues (Section 20)."""
        state = self.tasks.get(task_id)
        if not state:
            raise ValueError(f"Task '{task_id}' not found.")

        ok, msg = ConfirmationManager.apply_confirmation(state, confirmed, feedback)
        if ok and state.status == AgentStatus.EXECUTING:
            return await self.loop.run(state)
        return state

    async def switch_goal(self, current_task_id: str, new_goal: str) -> AgentState:
        """Cancels the running task and seamlessly launches the new goal (Section 31 & 62)."""
        if current_task_id in self.tasks:
            self.cancel_task(current_task_id)

        # Create new task
        new_task = self.create_task(CreateAgentTaskRequest(goal=new_goal))
        return await self.execute_task(new_task)

    def to_response(self, state: AgentState) -> AgentTaskResponse:
        """Converts internal AgentState to API response schema."""
        elapsed = (datetime.now(timezone.utc) - state.started_at).total_seconds()
        return AgentTaskResponse(
            task_id=state.task_id,
            goal=state.objective.goal,
            status=state.status,
            current_step=state.current_step_index,
            total_steps=len(state.plan),
            answer=state.final_answer or "",
            steps=state.plan,
            waiting_confirmation=state.waiting_confirmation,
            confirmation_prompt=state.confirmation_prompt,
            execution_time_seconds=round(elapsed, 2)
        )


# Singleton agent instance
stone_agent = StoneAutonomousAgent()
