"""
Stone 5.0 - Agent State Model
=============================
Maintains full lifecycle state, plan progression, observations, verifications,
and step retries for autonomous execution (Section 5).
"""

from typing import List, Dict, Any, Optional
from datetime import datetime, timezone
from pydantic import BaseModel, Field
import uuid

from backend.stone.agent.schemas import (
    AgentStatus, AutonomyLevel, AgentStep, AgentObservation, AgentVerification, AgentEvent
)
from backend.stone.agent.objectives import AgentObjective


class AgentState(BaseModel):
    """The central state of an autonomous Stone 5.0 task (Section 5)."""
    task_id: str = Field(default_factory=lambda: f"task_{uuid.uuid4().hex[:10]}")
    user_id: str = "default_user"
    conversation_id: str = "default_conv"
    objective: AgentObjective
    status: AgentStatus = AgentStatus.CREATED
    autonomy_level: AutonomyLevel = AutonomyLevel.LEVEL_4

    plan: List[AgentStep] = Field(default_factory=list)
    current_step_index: int = 0

    completed_steps: List[AgentStep] = Field(default_factory=list)
    failed_steps: List[AgentStep] = Field(default_factory=list)

    observations: List[AgentObservation] = Field(default_factory=list)
    tool_results: List[Dict[str, Any]] = Field(default_factory=list)
    verification_results: List[AgentVerification] = Field(default_factory=list)
    events: List[AgentEvent] = Field(default_factory=list)

    retries: int = 0
    replans: int = 0
    started_at: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))
    updated_at: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))

    final_answer: Optional[str] = None
    waiting_confirmation: bool = False
    confirmation_prompt: Optional[str] = None

    @property
    def current_step(self) -> Optional[AgentStep]:
        if 0 <= self.current_step_index < len(self.plan):
            return self.plan[self.current_step_index]
        return None

    @property
    def is_finished(self) -> bool:
        return self.status in [AgentStatus.COMPLETED, AgentStatus.FAILED, AgentStatus.CANCELLED]

    def add_event(self, event_type: str, message: str, data: Optional[Dict[str, Any]] = None) -> AgentEvent:
        event = AgentEvent(
            task_id=self.task_id,
            type=event_type,
            message=message,
            data=data
        )
        self.events.append(event)
        self.updated_at = datetime.now(timezone.utc)
        return event
