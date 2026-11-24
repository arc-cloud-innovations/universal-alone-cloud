"""Task Models for ALONE Cloud Automation & Intelligence Engine.
Defines strict data schemas for task states, planning, execution,
approvals, verification, and results.
"""

from enum import Enum
from typing import Optional, List, Dict, Any
from pydantic import BaseModel, Field
from datetime import datetime, timezone


class TaskStatus(str, Enum):
    RECEIVED = "RECEIVED"
    AUTHENTICATING = "AUTHENTICATING"
    ANALYZING = "ANALYZING"
    PLANNING = "PLANNING"
    WAITING_FOR_APPROVAL = "WAITING_FOR_APPROVAL"
    QUEUED = "QUEUED"
    RUNNING = "RUNNING"
    VERIFYING = "VERIFYING"
    COMPLETED = "COMPLETED"
    FAILED = "FAILED"
    BLOCKED = "BLOCKED"
    CANCELLED = "CANCELLED"
    RESPONSE_DELIVERED = "RESPONSE_DELIVERED"


class TaskCategory(str, Enum):
    GITHUB_AUTOMATION = "github_automation"
    REPOSITORY_ANALYSIS = "repository_analysis"
    BUG_FIX = "bug_fix"
    PR_GENERATION = "pr_generation"
    CODE_REFACTOR = "code_refactor"
    DEEP_RESEARCH = "deep_research"
    DEVICE_AUTOMATION = "device_automation"
    HYBRID_OPERATION = "hybrid_operation"


class ApprovalState(str, Enum):
    NOT_REQUIRED = "NOT_REQUIRED"
    WAITING_FOR_APPROVAL = "WAITING_FOR_APPROVAL"
    APPROVED = "APPROVED"
    REJECTED = "REJECTED"
    EXPIRED = "EXPIRED"


class RoutingTarget(str, Enum):
    CLOUD = "CLOUD"
    ANDROID = "ANDROID"
    MACOS = "MACOS"
    HYBRID = "HYBRID"


class RiskLevel(str, Enum):
    LOW = "LOW"
    MEDIUM = "MEDIUM"
    HIGH = "HIGH"
    CRITICAL = "CRITICAL"


class TaskPlanStep(BaseModel):
    step_number: int
    action: str
    description: str
    risk_level: RiskLevel = RiskLevel.LOW
    requires_approval: bool = False
    parameters: Dict[str, Any] = Field(default_factory=dict)
    expected_outcome: str = ""
    status: str = "pending"  # pending, running, completed, failed, skipped
    result: Optional[Dict[str, Any]] = None
    started_at: Optional[str] = None
    completed_at: Optional[str] = None


class TaskExecutionPlan(BaseModel):
    goal: str
    category: TaskCategory = TaskCategory.GITHUB_AUTOMATION
    strategy_slug: Optional[str] = None
    strategy_version: Optional[int] = None
    steps: List[TaskPlanStep] = Field(default_factory=list)
    required_integrations: List[str] = Field(default_factory=lambda: ["github"])
    required_permissions: List[str] = Field(default_factory=list)
    overall_risk: RiskLevel = RiskLevel.LOW
    requires_approval: bool = False


class TaskCheckpoint(BaseModel):
    step_number: int
    step_name: str
    state_data: Dict[str, Any] = Field(default_factory=dict)
    timestamp: str = Field(default_factory=lambda: datetime.now(timezone.utc).isoformat())


class TaskResult(BaseModel):
    task_id: str
    status: TaskStatus
    user_summary: str
    voice_response: Optional[str] = None
    actions_performed: List[str] = Field(default_factory=list)
    repositories_affected: List[str] = Field(default_factory=list)
    files_affected: List[str] = Field(default_factory=list)
    verification_evidence: Dict[str, Any] = Field(default_factory=dict)
    github_links: List[Dict[str, str]] = Field(default_factory=list)
    error_explanation: Optional[str] = None
    completed_at: str = Field(default_factory=lambda: datetime.now(timezone.utc).isoformat())


class TaskEvent(BaseModel):
    id: Optional[str] = None
    task_id: str
    user_id: str
    event_type: str
    status: TaskStatus
    message: str
    payload: Dict[str, Any] = Field(default_factory=dict)
    timestamp: str = Field(default_factory=lambda: datetime.now(timezone.utc).isoformat())


class TaskCreateRequest(BaseModel):
    task_description: str
    category: Optional[str] = "repository_analysis"
    target_repository: Optional[str] = None
    installation_id: Optional[int] = None
    parameters: Optional[Dict[str, Any]] = None
    require_approval: Optional[bool] = None
    source_device: Optional[str] = "android-alone-brain"


class TaskApprovalRequest(BaseModel):
    approved: bool = True
    reason: Optional[str] = None

