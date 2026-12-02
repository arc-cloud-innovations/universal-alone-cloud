"""
ALONE — Automation Agent Schemas.
Pydantic data models for the 10-stage task lifecycle, plans, events, and approvals.
"""

from enum import Enum
import time
import uuid
from typing import Any, Dict, List, Optional
from pydantic import BaseModel, Field


class AutomationTaskStatus(str, Enum):
    CREATED = "CREATED"
    ANALYZING = "ANALYZING"
    PLANNING = "PLANNING"
    WAITING_FOR_APPROVAL = "WAITING_FOR_APPROVAL"
    READY = "READY"
    RUNNING = "RUNNING"
    VERIFYING = "VERIFYING"
    RETRYING = "RETRYING"
    SUCCEEDED = "SUCCEEDED"
    FAILED = "FAILED"
    BLOCKED = "BLOCKED"
    CANCELLED = "CANCELLED"


class TaskPlanStep(BaseModel):
    step_number: int
    title: str
    description: str
    target_files: List[str] = Field(default_factory=list)
    action_type: str = "EDIT"  # CREATE, EDIT, DELETE, COMMAND, TEST
    requires_approval: bool = False
    status: str = "PENDING"  # PENDING, IN_PROGRESS, COMPLETED, FAILED


class AutomationTaskPlan(BaseModel):
    task_id: str
    summary: str
    steps: List[TaskPlanStep] = Field(default_factory=list)
    risk_assessment: str = "LOW"
    estimated_files_count: int = 1
    created_at_ms: int = Field(default_factory=lambda: int(time.time() * 1000))


class AutomationTaskEvent(BaseModel):
    event_id: str = Field(default_factory=lambda: str(uuid.uuid4()))
    task_id: str
    event_type: str  # LOG, STATE_CHANGE, TOOL_CALL, TOOL_RESULT, ERROR, METRIC
    message: str
    data: Dict[str, Any] = Field(default_factory=dict)
    timestamp_ms: int = Field(default_factory=lambda: int(time.time() * 1000))


class AutomationApprovalRequest(BaseModel):
    approval_id: str = Field(default_factory=lambda: str(uuid.uuid4()))
    task_id: str
    action_type: str  # FILE_DELETION, GIT_PUSH, PR_CREATION, COMMAND_EXECUTION
    description: str
    diff_preview: Optional[str] = None
    status: str = "PENDING"  # PENDING, APPROVED, REJECTED
    requested_at_ms: int = Field(default_factory=lambda: int(time.time() * 1000))
    resolved_at_ms: Optional[int] = None
    resolved_by: Optional[str] = None


class AutomationVerificationReport(BaseModel):
    task_id: str
    build_passed: bool
    tests_passed: int = 0
    tests_failed: int = 0
    tests_skipped: int = 0
    test_suite_output: str = ""
    diff_lines_added: int = 0
    diff_lines_removed: int = 0
    verified_files: List[str] = Field(default_factory=list)
    passed: bool = False


class AutomationTask(BaseModel):
    task_id: str = Field(default_factory=lambda: f"task_auto_{uuid.uuid4().hex[:12]}")
    user_id: Optional[str] = None
    project_id: str = "alone-core"
    project_path: Optional[str] = None
    repository_url: Optional[str] = None
    branch_name: str = "automation/patch"
    goal: str
    status: AutomationTaskStatus = AutomationTaskStatus.CREATED
    plan: Optional[AutomationTaskPlan] = None
    events: List[AutomationTaskEvent] = Field(default_factory=list)
    approvals: List[AutomationApprovalRequest] = Field(default_factory=list)
    verification: Optional[AutomationVerificationReport] = None
    error_message: Optional[str] = None
    created_at_ms: int = Field(default_factory=lambda: int(time.time() * 1000))
    updated_at_ms: int = Field(default_factory=lambda: int(time.time() * 1000))
