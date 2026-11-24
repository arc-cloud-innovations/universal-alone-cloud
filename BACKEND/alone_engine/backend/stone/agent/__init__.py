"""
Stone 5.0 - Autonomous Agent & ALONE Control Engine
===================================================
Unifies Research, Memory, Vision, and Tools into a controlled, verified,
self-correcting autonomous execution loop.
"""

from backend.stone.agent.schemas import (
    AutonomyLevel,
    ActionRisk,
    AgentStatus,
    AgentStep,
    AgentObservation,
    AgentVerification,
    AgentEvent,
    CreateAgentTaskRequest,
    AgentTaskResponse,
    ConfirmTaskRequest
)
from backend.stone.agent.objectives import AgentObjective, ObjectiveEngine
from backend.stone.agent.state import AgentState
from backend.stone.agent.loop import StoneAgentLoop
from backend.stone.agent.agent import StoneAutonomousAgent, stone_agent
from backend.stone.agent.budgets import BudgetController
from backend.stone.agent.policy import AgentPolicyEngine
from backend.stone.agent.stopping import StoppingController
from backend.stone.agent.permissions import AgentPermissionGuard
from backend.stone.agent.confirmation import ConfirmationManager
from backend.stone.agent.checkpoints import CheckpointManager

__all__ = [
    "AutonomyLevel",
    "ActionRisk",
    "AgentStatus",
    "AgentStep",
    "AgentObservation",
    "AgentVerification",
    "AgentEvent",
    "CreateAgentTaskRequest",
    "AgentTaskResponse",
    "ConfirmTaskRequest",
    "AgentObjective",
    "ObjectiveEngine",
    "AgentState",
    "StoneAgentLoop",
    "StoneAutonomousAgent",
    "stone_agent",
    "BudgetController",
    "AgentPolicyEngine",
    "StoppingController",
    "AgentPermissionGuard",
    "ConfirmationManager",
    "CheckpointManager"
]
