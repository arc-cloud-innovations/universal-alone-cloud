"""
ALONE Universal Cognitive Core Package.
Provides JARVIS-style universal intent understanding, adaptive reasoning, multi-tier memory,
autonomous agent task planning, and verification.
"""

from .adaptive_reasoner import AdaptiveReasoner, ReasoningMode, ReasoningResult
from .agent_planner import AgentPlanner, TaskNode, TaskPlan, TaskStatus
from .cognitive_core import AloneCognitiveCore, CognitiveExecutionResult
from .dialogue_context import DialogueState, DialogueTurn, get_dialogue_state
from .memory_system import CognitiveMemoryController, MemoryEpisode, get_memory_controller
from .universal_understanding import (
    CognitiveIntent,
    EntityNode,
    IntentGraph,
    ResponseDepth,
    UniversalUnderstandingEngine,
)
from .verification_gate import VerificationGate, VerificationResult

__all__ = [
    "AloneCognitiveCore",
    "CognitiveExecutionResult",
    "UniversalUnderstandingEngine",
    "CognitiveIntent",
    "ResponseDepth",
    "IntentGraph",
    "EntityNode",
    "AdaptiveReasoner",
    "ReasoningMode",
    "ReasoningResult",
    "AgentPlanner",
    "TaskPlan",
    "TaskNode",
    "TaskStatus",
    "DialogueState",
    "DialogueTurn",
    "get_dialogue_state",
    "CognitiveMemoryController",
    "MemoryEpisode",
    "get_memory_controller",
    "VerificationGate",
    "VerificationResult",
]
