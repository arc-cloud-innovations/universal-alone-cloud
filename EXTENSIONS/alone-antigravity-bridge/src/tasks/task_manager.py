"""Task communication manager and persistent lifecycle state machine."""

import time
import uuid
from dataclasses import dataclass, field
from enum import Enum
from typing import Dict, List, Optional, Set


class TaskLifecycleState(str, Enum):
    RECEIVED = "RECEIVED"
    AUTHENTICATING = "AUTHENTICATING"
    VALIDATING_PROJECT = "VALIDATING_PROJECT"
    RESOLVING_REPOSITORY = "RESOLVING_REPOSITORY"
    CREATING_TASK = "CREATING_TASK"
    QUEUED = "QUEUED"
    DISPATCHING = "DISPATCHING"
    EXECUTION_ACCEPTED = "EXECUTION_ACCEPTED"
    AGENT_ANALYZING = "AGENT_ANALYZING"
    AGENT_EXECUTING = "AGENT_EXECUTING"
    VERIFYING = "VERIFYING"
    SYNCHRONIZING_RESULTS = "SYNCHRONIZING_RESULTS"
    COMPLETED = "COMPLETED"
    WAITING_FOR_APPROVAL = "WAITING_FOR_APPROVAL"
    FAILED = "FAILED"
    CANCELLED = "CANCELLED"
    CONNECTION_LOST = "CONNECTION_LOST"
    RETRY_PENDING = "RETRY_PENDING"


_TERMINAL_STATES: Set[TaskLifecycleState] = {
    TaskLifecycleState.COMPLETED,
    TaskLifecycleState.FAILED,
    TaskLifecycleState.CANCELLED,
}


@dataclass
class BridgeTask:
    task_id: str
    user_id: str
    alone_conversation_id: str
    repository_name: str
    branch_name: str
    description: str
    antigravity_session_id: Optional[str] = None
    github_account_id: Optional[str] = None
    repository_id: Optional[str] = None
    priority: int = 5
    required_permissions: List[str] = field(default_factory=list)
    created_at_ms: int = field(default_factory=lambda: int(time.time() * 1000))
    correlation_id: str = field(default_factory=lambda: f"corr_{uuid.uuid4().hex[:12]}")
    idempotency_key: str = field(default_factory=lambda: f"idem_{uuid.uuid4().hex[:12]}")
    state: TaskLifecycleState = TaskLifecycleState.RECEIVED
    history: List[TaskLifecycleState] = field(default_factory=list)

    def __post_init__(self) -> None:
        if not self.history:
            self.history = [self.state]


class TaskCommunicationManager:
    """Tracks tasks, prevents duplicate idempotency keys, and enforces valid state transitions."""

    def __init__(self) -> None:
        self._tasks: Dict[str, BridgeTask] = {}
        self._idempotency_index: Dict[str, str] = {}

    def submit_task(self, task: BridgeTask) -> BridgeTask:
        if task.idempotency_key in self._idempotency_index:
            existing_id = self._idempotency_index[task.idempotency_key]
            return self._tasks[existing_id]
        self._tasks[task.task_id] = task
        self._idempotency_index[task.idempotency_key] = task.task_id
        return task

    def transition(self, task_id: str, next_state: TaskLifecycleState) -> BridgeTask:
        task = self._tasks[task_id]
        if task.state in _TERMINAL_STATES:
            raise ValueError(f"Cannot transition terminal task {task_id} from {task.state} to {next_state}")
        task.state = next_state
        task.history.append(next_state)
        return task

    def cancel_task(self, task_id: str, actor_user_id: str) -> BridgeTask:
        task = self._tasks[task_id]
        if task.user_id != actor_user_id:
            raise PermissionError("Cross-user task cancellation denied.")
        return self.transition(task_id, TaskLifecycleState.CANCELLED)

    def get_task(self, task_id: str) -> Optional[BridgeTask]:
        return self._tasks.get(task_id)
