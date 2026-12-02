"""Task State Management for Stone 2.0 (Section 24).

Tracks the complete lifecycle of tasks:
- created -> planning -> executing -> waiting_confirmation -> verifying -> completed / failed / cancelled
- Keeps step execution history, verification outcomes, and cancellation tokens.
"""
import time
from typing import Dict, Any, Optional, List
from pydantic import BaseModel, Field
from backend.stone.tools.schemas import TaskStatus, ActionPlan, VerificationResult
from backend.stone.tools.result import ToolResult


class TaskState(BaseModel):
    """Complete serialized state of a Stone 2.0 task."""

    task_id: str
    conversation_id: str = "default"
    goal: str
    status: TaskStatus = TaskStatus.CREATED
    plan: Optional[ActionPlan] = None
    current_step: Optional[str] = None
    completed_steps: List[str] = Field(default_factory=list)
    failed_steps: List[str] = Field(default_factory=list)
    tool_results: Dict[str, ToolResult] = Field(default_factory=dict)
    verification_results: Dict[str, VerificationResult] = Field(default_factory=dict)
    pending_confirmation: Optional[Dict[str, Any]] = None
    final_answer: Optional[str] = None
    is_cancelled: bool = False
    created_at: float = Field(default_factory=time.time)
    updated_at: float = Field(default_factory=time.time)

    def mark_step_completed(self, step_id: str, result: ToolResult, verification: VerificationResult) -> None:
        self.completed_steps.append(step_id)
        self.tool_results[step_id] = result
        self.verification_results[step_id] = verification
        self.updated_at = time.time()

    def mark_step_failed(self, step_id: str, result: ToolResult, verification: Optional[VerificationResult] = None) -> None:
        self.failed_steps.append(step_id)
        self.tool_results[step_id] = result
        if verification:
            self.verification_results[step_id] = verification
        self.status = TaskStatus.FAILED
        self.updated_at = time.time()

    def cancel(self) -> None:
        self.is_cancelled = True
        self.status = TaskStatus.CANCELLED
        self.updated_at = time.time()


class TaskStateManager:
    """In-memory active task registry and state coordinator."""

    def __init__(self):
        self._tasks: Dict[str, TaskState] = {}

    def create_task(self, task_id: str, goal: str, conversation_id: str = "default") -> TaskState:
        state = TaskState(task_id=task_id, goal=goal, conversation_id=conversation_id)
        self._tasks[task_id] = state
        return state

    def get_task(self, task_id: str) -> Optional[TaskState]:
        return self._tasks.get(task_id)

    def update_task(self, state: TaskState) -> None:
        state.updated_at = time.time()
        self._tasks[state.task_id] = state

    def cancel_task(self, task_id: str) -> bool:
        task = self.get_task(task_id)
        if task:
            task.cancel()
            return True
        return False


# Singleton active task manager
default_task_state_manager = TaskStateManager()
