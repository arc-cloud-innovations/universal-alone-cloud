"""ALONE ALONE Brain — Structured Output Schemas.

Normalized contracts for ALONE Brain output, tool execution requests,
and agent observation/verification states.
"""
from dataclasses import dataclass, field
from enum import Enum
from typing import Any, Dict, List, Optional


class ModelErrorType(str, Enum):
    """Categorized errors in the ALONE Brain processing pipeline."""
    MODEL_UNAVAILABLE = "MODEL_UNAVAILABLE"
    TOOL_UNAVAILABLE = "TOOL_UNAVAILABLE"
    ACTION_FAILED = "ACTION_FAILED"
    VERIFICATION_FAILED = "VERIFICATION_FAILED"
    INVALID_MODEL_RESPONSE = "INVALID_MODEL_RESPONSE"
    TIMEOUT = "TIMEOUT"
    PERMISSION_DENIED = "PERMISSION_DENIED"


class ModelError(Exception):
    """Structured ALONE Brain error with explicit error type."""
    def __init__(
        self,
        error_type: ModelErrorType,
        message: str,
        details: Optional[Dict[str, Any]] = None,
    ):
        super().__init__(f"[{error_type.value}] {message}")
        self.error_type = error_type
        self.message = message
        self.details = details or {}


@dataclass
class AgentStep:
    """A discrete execution action in a multi-step agent plan."""
    step_index: int
    description: str
    tool: str
    parameters: Dict[str, Any] = field(default_factory=dict)
    expected_condition: Optional[str] = None
    executed: bool = False
    verified: bool = False


@dataclass
class ActionResult:
    """Result of an executed tool action."""
    tool_name: str
    success: bool
    output: Any = None
    error: Optional[str] = None
    execution_time_ms: float = 0.0


@dataclass
class ObservationState:
    """Current on-device observation captured by Android agent."""
    screen_title: str = ""
    package_name: str = ""
    visible_elements: List[str] = field(default_factory=list)
    raw_text: str = ""
    timestamp: float = 0.0


@dataclass
class VerificationResult:
    """Result of post-action verification."""
    verified: bool
    condition: str = ""
    actual_state: str = ""
    message: str = ""


@dataclass
class Model10Output:
    """Normalized structured response produced by ALONE ALONE Brain."""
    intent: str
    goal: str
    confidence: float
    requires_action: bool
    requires_tool: bool
    tools: List[str] = field(default_factory=list)
    parameters: Dict[str, Any] = field(default_factory=dict)
    steps: List[str] = field(default_factory=list)
    structured_steps: List[AgentStep] = field(default_factory=list)
    response: str = ""
    reasoning_summary: Optional[str] = None
    model_version: str = "1.0.0"
    provider: str = "ollama"
    model_name: str = ""
    latency_ms: float = 0.0
    metadata: Dict[str, Any] = field(default_factory=dict)

    def to_dict(self) -> Dict[str, Any]:
        """Convert output to serializable dictionary."""
        return {
            "intent": self.intent,
            "goal": self.goal,
            "confidence": self.confidence,
            "requires_action": self.requires_action,
            "requires_tool": self.requires_tool,
            "tools": self.tools,
            "parameters": self.parameters,
            "steps": self.steps,
            "response": self.response,
            "reasoning_summary": self.reasoning_summary,
            "model_version": self.model_version,
            "provider": self.provider,
            "model_name": self.model_name,
            "latency_ms": self.latency_ms,
            "metadata": self.metadata,
        }
