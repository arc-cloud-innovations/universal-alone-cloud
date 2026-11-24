"""
Stone 5.0 - Agent Schemas & Enumerations
========================================
Defines autonomy levels, risk classifications, agent statuses, step models,
and streaming event structures (Sections 3, 5, 21, 33).
"""

from enum import Enum
from typing import Optional, List, Dict, Any, Union
from datetime import datetime, timezone
from pydantic import BaseModel, Field
import uuid


class AutonomyLevel(str, Enum):
    LEVEL_0 = "level_0"  # Chat only
    LEVEL_1 = "level_1"  # Suggest actions
    LEVEL_2 = "level_2"  # Safe read-only actions
    LEVEL_3 = "level_3"  # Reversible actions
    LEVEL_4 = "level_4"  # Multi-step autonomous execution (Default)
    LEVEL_5 = "level_5"  # Extended workflows with explicit authorization


class ActionRisk(str, Enum):
    READ_ONLY = "read_only"
    LOW_RISK = "low_risk"
    REVERSIBLE = "reversible"
    SIDE_EFFECT = "side_effect"
    HIGH_IMPACT = "high_impact"
    IRREVERSIBLE = "irreversible"
    SENSITIVE = "sensitive"


class AgentStatus(str, Enum):
    CREATED = "created"
    UNDERSTANDING = "understanding"
    PLANNING = "planning"
    WAITING_CONFIRMATION = "waiting_confirmation"
    EXECUTING = "executing"
    OBSERVING = "observing"
    VERIFYING = "verifying"
    RECOVERING = "recovering"
    REPLANNING = "replanning"
    PAUSED = "paused"
    COMPLETED = "completed"
    FAILED = "failed"
    CANCELLED = "cancelled"


class AgentStep(BaseModel):
    """An individual action step inside an agent plan."""
    id: str = Field(default_factory=lambda: f"step_{uuid.uuid4().hex[:6]}")
    description: str
    action: str  # tool name or capability (e.g. 'android.open_app', 'vision.ground', 'calculator')
    arguments: Dict[str, Any] = Field(default_factory=dict)
    depends_on: List[str] = Field(default_factory=list)
    status: str = "pending"  # pending, executing, completed, failed, skipped
    expected_observation: Optional[str] = None
    risk_level: str = ActionRisk.LOW_RISK.value
    retries: int = 0


class AgentObservation(BaseModel):
    """Observation captured after step execution."""
    step_id: str
    observation_type: str  # tool_result, screen, diff, error, state
    data: Any
    timestamp: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))


class AgentVerification(BaseModel):
    """Evidence-based outcome of step verification."""
    step_id: str
    success: bool
    evidence: str
    reason: str
    timestamp: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))


class AgentEvent(BaseModel):
    """Streaming lifecycle event for UI and telemetry."""
    event_id: str = Field(default_factory=lambda: f"evt_{uuid.uuid4().hex[:8]}")
    task_id: str
    type: str  # agent.created, agent.planning, agent.tool_executing, agent.verifying, agent.progress, etc.
    message: str
    data: Optional[Dict[str, Any]] = None
    timestamp: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))


class CreateAgentTaskRequest(BaseModel):
    """Request to create and execute an autonomous agent task."""
    goal: str
    user_id: str = "default_user"
    conversation_id: str = "default_conv"
    autonomy_level: AutonomyLevel = AutonomyLevel.LEVEL_4
    context: Optional[Dict[str, Any]] = None


class AgentTaskResponse(BaseModel):
    """Detailed response of an agent task state."""
    task_id: str
    goal: str
    status: AgentStatus
    current_step: int = 0
    total_steps: int = 0
    answer: str = ""
    steps: List[AgentStep] = Field(default_factory=list)
    waiting_confirmation: bool = False
    confirmation_prompt: Optional[str] = None
    execution_time_seconds: float = 0.0


class ConfirmTaskRequest(BaseModel):
    """User response to confirmation prompt."""
    confirmed: bool
    user_feedback: Optional[str] = None
