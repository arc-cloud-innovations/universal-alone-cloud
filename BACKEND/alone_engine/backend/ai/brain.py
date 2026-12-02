"""ALONE Master AI Brain — Provider-Neutral Cognitive Architecture.

The central intelligence layer of ALONE. Orchestrates Natural Language Understanding,
Reasoning, Planning, Tool Selection, and Response Generation via the ModelRouter,
allowing dynamic switching between local Ollama models and cloud fallback providers.
"""
import logging
from typing import Any, AsyncGenerator, Dict, List, Optional

from backend.ai.config import AIConfig, get_ai_config
from backend.ai.router.model_registry import ModelRegistry
from backend.ai.router.routing_policy import RoutingPolicy, TaskType
from backend.ai.router.model_router import ModelRouter
from backend.ai.providers.base_provider import ModelResponse

logger = logging.getLogger("alone.ai.brain")


class AIBrain:
    """Provider-neutral cognitive intelligence orchestrator for ALONE."""

    _instance: Optional["AIBrain"] = None

    def __init__(
        self,
        router: Optional[ModelRouter] = None,
        config: Optional[AIConfig] = None,
    ):
        self.config = config or get_ai_config()
        if router:
            self.router = router
        else:
            self.router = self._build_default_router(self.config)
        
        from backend.ai.model import ALONEBrain
        self.alone_brain = ALONEBrain(router=self.router, config=self.config)
        logger.info("AIBrain initialized with default provider: %s and ALONE Brain", self.config.default_provider)

    async def process_alone_brain(
        self,
        user_input: str,
        device_context: Optional[Any] = None,
    ) -> Any:
        """Process user input through ALONE ALONE Brain."""
        return await self.alone_brain.process(user_input, device_context=device_context)

    @classmethod
    def _build_default_router(cls, config: AIConfig) -> ModelRouter:
        """Construct the standard ModelRouter powered by Stone 1.0."""
        return ModelRouter(config=config)

    @classmethod
    def get_instance(cls, config: Optional[AIConfig] = None) -> "AIBrain":
        """Singleton accessor for AIBrain."""
        if cls._instance is None:
            cls._instance = cls(config=config)
        return cls._instance

    @classmethod
    def reset_instance(cls) -> None:
        """Reset singleton instance (useful for testing)."""
        cls._instance = None

    async def understand(
        self,
        user_input: str,
        context: Optional[Dict[str, Any]] = None,
    ) -> Dict[str, Any]:
        """Understand natural language input and extract intent, entities, and parameters."""
        prompt = (
            f"Analyze the following user command in an Android/desktop assistant context:\n"
            f"Command: \"{user_input}\"\n"
            f"Context: {context or {}}\n"
            f"Identify intent, confidence (0.0 to 1.0), and extracted parameters/entities. "
            f"Return in concise JSON format."
        )
        response = await self.router.generate(
            prompt=prompt,
            task_type=TaskType.CHAT,
            system_prompt="You are ALONE's Natural Language Understanding Engine. Respond with structured intent analysis.",
            temperature=0.1,
        )
        return {
            "raw_analysis": response.content,
            "provider": response.provider_name,
            "model": response.model_name,
            "latency_ms": response.latency_ms,
        }

    async def reason(
        self,
        intent_data: Dict[str, Any],
        context: Optional[Dict[str, Any]] = None,
    ) -> Dict[str, Any]:
        """Cognitively evaluate safety, permissions, prerequisites, and risk levels."""
        prompt = (
            f"Evaluate the execution safety and prerequisites for the following intent:\n"
            f"Intent: {intent_data}\n"
            f"Context: {context or {}}\n"
            f"Determine risk level (LOW, MEDIUM, HIGH, CRITICAL), whether confirmation is required, "
            f"and required permissions."
        )
        response = await self.router.generate(
            prompt=prompt,
            task_type=TaskType.REASONING,
            system_prompt="You are ALONE's Cognitive Reasoning Engine. Assess execution risk and policy safety.",
            temperature=0.1,
        )
        return {
            "reasoning": response.content,
            "provider": response.provider_name,
            "model": response.model_name,
            "latency_ms": response.latency_ms,
        }

    async def plan(
        self,
        user_input: str,
        context: Optional[Dict[str, Any]] = None,
    ) -> Dict[str, Any]:
        """Decompose a command into an actionable sequence of tool/action primitives."""
        prompt = (
            f"Create an execution plan for command: \"{user_input}\"\n"
            f"Context: {context or {}}\n"
            f"Follow the OBSERVE -> PLAN -> ACTION -> VERIFY loop. Output action steps."
        )
        response = await self.router.generate(
            prompt=prompt,
            task_type=TaskType.PLANNING,
            system_prompt="You are ALONE's Task Planner. Decompose instructions into strict, deterministic steps.",
            temperature=0.1,
        )
        return {
            "plan_raw": response.content,
            "provider": response.provider_name,
            "model": response.model_name,
            "latency_ms": response.latency_ms,
        }

    async def select_tool(
        self,
        intent: Dict[str, Any],
        available_tools: Optional[List[Dict[str, Any]]] = None,
        context: Optional[Dict[str, Any]] = None,
    ) -> Dict[str, Any]:
        """Select the optimal tool and formulate parameters adhering to tool schema."""
        prompt = (
            f"Select the best matching tool for intent: {intent}\n"
            f"Available tools: {available_tools or []}\n"
            f"Context: {context or {}}\n"
            f"Output the tool name and arguments."
        )
        response = await self.router.generate(
            prompt=prompt,
            task_type=TaskType.TOOL_SELECTION,
            system_prompt="You are ALONE's Tool Selection Engine. Match user intent to concrete tool primitives.",
            temperature=0.1,
        )
        return {
            "selection": response.content,
            "provider": response.provider_name,
            "model": response.model_name,
            "latency_ms": response.latency_ms,
        }

    async def generate_response(
        self,
        user_request: str,
        plan_summary: str,
        execution_results: Dict[str, Any],
        success: bool,
    ) -> str:
        """Synthesize a natural, Jarvis-like voice/text response summarizing execution."""
        prompt = (
            f"Request: \"{user_request}\"\n"
            f"Plan executed: {plan_summary}\n"
            f"Results: {execution_results}\n"
            f"Status: {'Success' if success else 'Failure'}\n"
            f"Give a concise, natural, polite Jarvis-style response informing the user."
        )
        response = await self.router.generate(
            prompt=prompt,
            task_type=TaskType.CHAT,
            system_prompt="You are ALONE, an intelligent Jarvis-like personal assistant. Be polite, natural, crisp and helpful.",
            temperature=0.7,
        )
        return response.content

    async def stream_response(
        self,
        user_input: str,
        system_prompt: Optional[str] = None,
    ) -> AsyncGenerator[str, None]:
        """Stream conversational tokens in real time from the routed model."""
        sys_prompt = system_prompt or "You are ALONE, an intelligent Jarvis-like Android AI assistant."
        async for token in self.router.stream(
            prompt=user_input,
            task_type=TaskType.CHAT,
            system_prompt=sys_prompt,
        ):
            yield token
