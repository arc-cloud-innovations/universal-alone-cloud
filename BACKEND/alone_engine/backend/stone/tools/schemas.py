"""Core schemas for Stone 2.0 Tool Intelligence (Sections 3, 13, 15, 17, 20, 24)."""
from enum import Enum
from typing import Dict, Any, List, Optional
from pydantic import BaseModel, Field
from backend.stone.tools.result import ToolResult


class ToolPermissionLevel(str, Enum):
    READ_ONLY = "read-only"
    REVERSIBLE = "reversible"
    SIDE_EFFECT = "side-effect"
    DESTRUCTIVE = "destructive"
    SENSITIVE = "sensitive"


class ActionImpact(str, Enum):
    READ = "read"
    SAFE = "safe"
    SIDE_EFFECT = "side-effect"
    HIGH_IMPACT = "high-impact"


class TaskPriority(str, Enum):
    INFORMATIONAL = "informational"
    RESEARCH = "research"
    READ_ONLY_ACTION = "read-only action"
    REVERSIBLE_ACTION = "reversible action"
    SIDE_EFFECT_ACTION = "side-effect action"
    HIGH_IMPACT_ACTION = "high-impact action"


class TaskStatus(str, Enum):
    CREATED = "created"
    PLANNING = "planning"
    EXECUTING = "executing"
    WAITING_CONFIRMATION = "waiting_confirmation"
    VERIFYING = "verifying"
    COMPLETED = "completed"
    FAILED = "failed"
    CANCELLED = "cancelled"


class ObservationStatus(str, Enum):
    SUCCESS = "success"
    PARTIAL = "partial"
    FAILED = "failed"
    UNEXPECTED = "unexpected"
    REQUIRES_FOLLOWUP = "requires_followup"


class ActionStep(BaseModel):
    step_id: str = Field(..., description="Unique step identifier e.g. '1', '2'")
    tool: str = Field(..., description="Registered tool name")
    arguments: Dict[str, Any] = Field(default_factory=dict, description="Validated tool arguments")
    depends_on: List[str] = Field(default_factory=list, description="List of step_ids this step depends on")
    verification_required: bool = Field(default=True, description="Whether result verification is required")
    impact: ActionImpact = Field(default=ActionImpact.SAFE, description="Impact level of this action")
    condition: Optional[str] = Field(default=None, description="Deterministic conditional expression")


class ActionPlan(BaseModel):
    task_id: str
    goal: str
    steps: List[ActionStep] = Field(default_factory=list)


class VerificationResult(BaseModel):
    verified: bool
    reason: str
    confidence: float = 1.0
    evidence: Optional[Dict[str, Any]] = None


class SelectedToolInfo(BaseModel):
    name: str
    reason: str


class ToolSelection(BaseModel):
    requires_tools: bool
    selected_tools: List[SelectedToolInfo] = Field(default_factory=list)


class ToolDefinition(BaseModel):
    name: str
    description: str
    input_schema: Dict[str, Any]
    output_schema: Dict[str, Any]
    permission_level: ToolPermissionLevel = ToolPermissionLevel.READ_ONLY
    impact: ActionImpact = ActionImpact.SAFE
    requires_confirmation: bool = False
