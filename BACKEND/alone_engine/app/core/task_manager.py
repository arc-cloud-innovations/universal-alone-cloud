"""
ALONE — Task Manager
Tracks end-to-end task lifecycle, progress, and verification states across the ALONE Brain.
"""

import uuid
import time
from enum import Enum
from typing import Dict, Any, List, Optional
from pydantic import BaseModel, Field
from app.ai.schemas import TaskPlan, PrimitiveAction
from app.core.event_bus import get_event_bus, Events
from app.utils.logger import get_logger

logger = get_logger("core.task_manager")


class TaskStatus(str, Enum):
    CREATED = "CREATED"
    UNDERSTANDING = "UNDERSTANDING"
    PLANNING = "PLANNING"
    WAITING_CONFIRMATION = "WAITING_CONFIRMATION"
    EXECUTING = "EXECUTING"
    VERIFYING = "VERIFYING"
    RECOVERING = "RECOVERING"
    PAUSED = "PAUSED"
    COMPLETED = "COMPLETED"
    FAILED = "FAILED"
    CANCELLED = "CANCELLED"


class TaskRecord(BaseModel):
    task_id: str = Field(default_factory=lambda: str(uuid.uuid4()))
    user_request: str
    intent: Optional[str] = None
    status: TaskStatus = TaskStatus.CREATED
    device: str = "macbook-01"
    plan: Optional[TaskPlan] = None
    current_action_index: int = 0
    current_action: Optional[PrimitiveAction] = None
    progress: float = 0.0
    errors: List[str] = Field(default_factory=list)
    verification_results: Dict[str, Any] = Field(default_factory=dict)
    completion_summary: Optional[str] = None
    created_at: float = Field(default_factory=time.time)
    updated_at: float = Field(default_factory=time.time)


class TaskManager:
    """Central manager for active and historical ALONE tasks."""

    _instance: Optional["TaskManager"] = None

    def __init__(self):
        self._tasks: Dict[str, TaskRecord] = {}
        self._active_task_id: Optional[str] = None
        self.bus = get_event_bus()

    @classmethod
    def get_instance(cls) -> "TaskManager":
        if cls._instance is None:
            cls._instance = cls()
        return cls._instance

    def create_task(self, user_request: str, device: str = "local") -> TaskRecord:
        """Creates and registers a new task."""
        task = TaskRecord(user_request=user_request, device=device)
        self._tasks[task.task_id] = task
        self._active_task_id = task.task_id
        logger.info(f"Task created: {task.task_id} - '{user_request}'")
        self._emit_change(task, Events.TASK_CREATED)
        return task

    def update_status(self, task_id: str, status: TaskStatus, error: Optional[str] = None) -> Optional[TaskRecord]:
        """Transitions a task to a new status."""
        task = self._tasks.get(task_id)
        if not task:
            logger.warning(f"Attempted to update non-existent task {task_id}")
            return None

        task.status = status
        task.updated_at = time.time()
        if error:
            task.errors.append(error)

        logger.info(f"Task {task_id} status updated to {status.value}")

        event_name = Events.TASK_PROGRESS
        if status == TaskStatus.COMPLETED:
            event_name = Events.TASK_COMPLETED
            task.progress = 1.0
        elif status == TaskStatus.FAILED:
            event_name = Events.TASK_FAILED

        self._emit_change(task, event_name)
        return task

    def attach_plan(self, task_id: str, plan: TaskPlan) -> Optional[TaskRecord]:
        """Attaches a generated TaskPlan to the task record."""
        task = self._tasks.get(task_id)
        if not task:
            return None
        task.plan = plan
        task.intent = plan.intent
        task.status = TaskStatus.PLANNING
        task.updated_at = time.time()
        self._emit_change(task, Events.PLAN_CREATED)
        return task

    def step_action(self, task_id: str, action_index: int, action: PrimitiveAction) -> Optional[TaskRecord]:
        """Updates the actively executing primitive action and recalculates progress."""
        task = self._tasks.get(task_id)
        if not task:
            return None

        task.current_action_index = action_index
        task.current_action = action
        task.status = TaskStatus.EXECUTING
        task.updated_at = time.time()

        if task.plan and len(task.plan.actions) > 0:
            task.progress = min(1.0, float(action_index) / float(len(task.plan.actions)))

        self._emit_change(task, Events.ACTION_STARTED)
        return task

    def get_task(self, task_id: str) -> Optional[TaskRecord]:
        return self._tasks.get(task_id)

    def get_active_task(self) -> Optional[TaskRecord]:
        return self._tasks.get(self._active_task_id) if self._active_task_id else None

    def list_tasks(self, limit: int = 50) -> List[TaskRecord]:
        return sorted(list(self._tasks.values()), key=lambda t: t.created_at, reverse=True)[:limit]

    def _emit_change(self, task: TaskRecord, event: str):
        self.bus.publish(event, {
            "task_id": task.task_id,
            "status": task.status.value,
            "user_request": task.user_request,
            "progress": task.progress,
            "current_action": task.current_action.model_dump() if task.current_action else None,
            "errors": task.errors
        })
