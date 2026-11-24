"""ALONE — Stone 1.0 AI Brain.
Universal cognitive intelligence orchestrating Natural Language Understanding,
Task Decomposition, Dynamic Planning, Tool Selection, Result Interpretation, and Error Recovery.
Zero external LLM dependencies (No Mistral, Ollama, OpenAI, Gemini, Claude).
"""

from typing import Dict, Any, List, Optional
from abc import ABC, abstractmethod

from app.ai.stone_client import get_stone_client, StoneClient
from app.ai.intent_analyzer import IntentAnalyzer
from app.ai.context_analyzer import ContextAnalyzer
from app.ai.reasoning import ReasoningEngine, ReasoningResult
from app.ai.planner import TaskPlanner
from app.ai.action_generator import ActionGenerator
from app.ai.tool_selector import ToolSelector
from app.ai.result_interpreter import ResultInterpreter
from app.ai.recovery_planner import RecoveryPlanner
from app.ai.response_generator import ResponseGenerator
from app.ai.structured_output import StructuredOutputValidator
from app.ai.schemas import (
    IntentResult,
    TaskPlan,
    ToolCall,
    PrimitiveAction,
    ExecutionResult,
    RiskLevel,
)
from app.utils.logger import get_logger

logger = get_logger("ai.brain")


class StoneBrain:
    """The central intelligence layer of ALONE powered by STONE 1.0."""

    _instance: Optional["StoneBrain"] = None

    def __init__(self, api_key: Optional[str] = None):
        self.client: StoneClient = get_stone_client()
        self.intent_analyzer = IntentAnalyzer()
        self.context_analyzer = ContextAnalyzer()
        self.reasoning_engine = ReasoningEngine()
        self.planner = TaskPlanner()
        self.action_generator = ActionGenerator()
        self.tool_selector = ToolSelector()
        self.result_interpreter = ResultInterpreter()
        self.recovery_planner = RecoveryPlanner()
        self.response_generator = ResponseGenerator()
        self.structured_output = StructuredOutputValidator()
        logger.info("StoneBrain initialized with independent Stone 1.0 pipeline.")

    @classmethod
    def get_instance(cls, api_key: Optional[str] = None) -> "StoneBrain":
        if cls._instance is None:
            cls._instance = cls(api_key=api_key)
        return cls._instance

    def understand(self, user_input: str, context: Optional[Dict[str, Any]] = None) -> IntentResult:
        """Understands user natural language utterance and detects objective intent."""
        ctx = context or self.context_analyzer.get_active_context()
        return self.intent_analyzer.analyze(user_input, ctx)

    def reason(self, intent: IntentResult, context: Optional[Dict[str, Any]] = None) -> ReasoningResult:
        """Cognitively reasons over intent, permissions, safety risks, and capabilities."""
        ctx = context or self.context_analyzer.get_active_context()
        return self.reasoning_engine.reason(intent, ctx)

    def plan(self, user_input: str, context: Optional[Dict[str, Any]] = None) -> TaskPlan:
        """Decomposes a complex request into an adaptive step-by-step TaskPlan."""
        ctx = context or self.context_analyzer.get_active_context()
        intent_res = self.understand(user_input, ctx)
        reasoning_res = self.reason(intent_res, ctx)
        return self.planner.plan(user_input, intent_res, reasoning_res, ctx)

    def execute_and_interpret(
        self,
        action: PrimitiveAction,
        result: ExecutionResult,
        context: Optional[Dict[str, Any]] = None,
    ) -> str:
        """Interprets executed action results into natural human observations."""
        return self.result_interpreter.interpret(action, result, context)

    def handle_failure(
        self,
        failed_action: PrimitiveAction,
        error: str,
        current_plan: TaskPlan,
        context: Optional[Dict[str, Any]] = None,
    ) -> Optional[TaskPlan]:
        """Recovers from unexpected execution failures dynamically."""
        return self.recovery_planner.plan_recovery(failed_action, error, current_plan, context)

    def synthesize_response(
        self,
        user_request: str,
        plan: TaskPlan,
        results: Dict[str, Any],
        success: bool,
    ) -> str:
        """Synthesizes human-friendly response for user notification and UI display."""
        return self.response_generator.generate_task_response(
            user_request, plan, results, success
        )


class AIProvider(ABC):
    """Abstract interface for AI brain providers in ALONE."""

    @property
    @abstractmethod
    def provider_name(self) -> str:
        pass

    @abstractmethod
    def generate(self, prompt: str, context: str = "") -> str:
        pass

    @abstractmethod
    def plan(self, user_input: str, tools_schema: List[Dict[str, Any]], context: str = "") -> Dict[str, Any]:
        pass

    @abstractmethod
    def understand(self, user_input: str) -> Dict[str, Any]:
        pass


class StoneProvider(AIProvider):
    """Primary Stone 1.0 provider for ALONE."""

    def __init__(self, **kwargs):
        self.brain = StoneBrain.get_instance()

    @property
    def provider_name(self) -> str:
        return "stone"

    @property
    def model(self) -> str:
        return "stone-1.0"

    def generate(self, prompt: str, context: str = "") -> str:
        return self.brain.client.complete(f"{context}\n\n{prompt}" if context else prompt)

    def plan(self, user_input: str, tools_schema: List[Dict[str, Any]], context: str = "") -> Dict[str, Any]:
        task_plan = self.brain.plan(user_input)
        tool_name = None
        lower_input = user_input.lower()
        for t in tools_schema:
            t_name = t.get("name", "")
            if t_name == "get_ram" and "ram" in lower_input:
                tool_name = "get_ram"
                break
        if not tool_name and task_plan.actions:
            tool_name = task_plan.actions[0].type.value
        return {
            "tool": tool_name,
            "parameters": task_plan.actions[0].parameters if task_plan.actions else {},
            "actions": [a.model_dump() for a in task_plan.actions],
            "reasoning": getattr(task_plan, "reasoning", "Deterministic plan"),
            "task_id": task_plan.task_id,
        }

    def understand(self, user_input: str) -> Dict[str, Any]:
        intent_res = self.brain.understand(user_input)
        tool = "take_screenshot" if "screenshot" in user_input.lower() else intent_res.intent.value
        return {
            "intent": intent_res.intent.value,
            "tool": tool,
            "confidence": intent_res.confidence,
            "parameters": intent_res.entities,
        }


def get_ai_provider(provider_type: str = "stone", **kwargs) -> AIProvider:
    return StoneProvider()


# Compatibility aliases for remaining internal modules
MistralBrain = StoneBrain
MistralProvider = StoneProvider
LocalFallbackProvider = StoneProvider
