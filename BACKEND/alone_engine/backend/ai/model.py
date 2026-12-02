"""ALONE ALONE Brain — Core AI Brain.

The primary intelligence layer of the ALONE AI Assistant. Coordinates natural language
understanding, context management, intent detection, cognitive reasoning, multi-step
action planning, tool selection, observation/verification loops, and natural response synthesis.
"""
import time
import logging
from typing import Any, AsyncGenerator, Dict, List, Optional, Tuple

from backend.ai.config import AIConfig, get_ai_config
from backend.ai.context import ContextManager, DeviceContext, ConversationContext
from backend.ai.intent import IntentCategory, IntentDetector, IntentAnalysis
from backend.ai.reasoning import BrainReasoningEngine
from backend.ai.planner import BrainPlanner
from backend.ai.tool_selector import BrainToolSelector
from backend.ai.response import NaturalResponseEngine
from backend.ai.router.model_router import ModelRouter
from backend.ai.router.routing_policy import TaskType
from backend.ai.schemas import (
    Model10Output,
    AgentStep,
    ActionResult,
    ObservationState,
    VerificationResult,
    ModelError,
    ModelErrorType,
)

logger = logging.getLogger("alone.ai.model")


class ALONEBrain:
    """ALONE ALONE Brain — Cognitive Assistant and Agent Brain."""

    MODEL_NAME = "ALONE Model"
    MODEL_VERSION = "1.0.0"

    _instance: Optional["ALONEBrain"] = None

    def __init__(
        self,
        router: Optional[ModelRouter] = None,
        config: Optional[AIConfig] = None,
        context_manager: Optional[ContextManager] = None,
    ):
        self.config = config or get_ai_config()
        from backend.ai.brain import AIBrain
        self.router = router or AIBrain.get_instance(config=self.config).router
        self.context_manager = context_manager or ContextManager()
        self.intent_detector = IntentDetector(router=self.router)
        self.reasoning_engine = BrainReasoningEngine(router=self.router)
        self.planner = BrainPlanner(router=self.router)
        self.tool_selector = BrainToolSelector(router=self.router)
        self.response_engine = NaturalResponseEngine()
        logger.info("%s v%s initialized with router providers: %s", self.MODEL_NAME, self.MODEL_VERSION, self.router.list_providers())

    @classmethod
    def get_instance(cls, config: Optional[AIConfig] = None) -> "ALONEBrain":
        if cls._instance is None:
            cls._instance = cls(config=config)
        return cls._instance

    @classmethod
    def reset_instance(cls) -> None:
        cls._instance = None

    async def health_check(self) -> Dict[str, Any]:
        """Verify model engine health and connected providers."""
        provider_health = await self.router.health_check()
        return {
            "model_name": self.MODEL_NAME,
            "model_version": self.MODEL_VERSION,
            "healthy": any(h.healthy for h in provider_health.values()),
            "providers": {k: v.healthy for k, v in provider_health.items()},
        }

    async def process(
        self,
        user_input: str,
        device_context: Optional[DeviceContext] = None,
        session_id: Optional[str] = None,
    ) -> Model10Output:
        """Execute the complete ALONE Brain cognitive pipeline for a user utterance."""
        start_time = time.time()
        clean_input = user_input.strip()

        # 1. Update Context
        if device_context:
            self.context_manager.update_device_context(device_context)
        self.context_manager.record_user_turn(clean_input)

        # 2. Check Referential Follow-up
        resolved_goal = self.context_manager.conversation.resolve_reference(clean_input)
        effective_query = resolved_goal or clean_input

        # 3. Intent Detection
        ctx_prompt = self.context_manager.build_prompt_context()
        intent_analysis: IntentAnalysis = await self.intent_detector.detect(
            user_input=effective_query,
            conversation_context=ctx_prompt["conversation_context"],
            device_context=ctx_prompt["device_context"],
        )

        # 4. Tool Requirement Decision
        requires_tool, recommended_tools = self.tool_selector.decide_tool_requirement(
            intent_str=intent_analysis.category.value,
            query=effective_query,
        )

        requires_action = intent_analysis.requires_action or requires_tool
        selected_tools = recommended_tools or intent_analysis.suggested_tools

        # 5. Strict Device State Safety Check (Never invent device state!)
        if intent_analysis.category == IntentCategory.SYSTEM_INFORMATION:
            if "battery" in effective_query.lower() and not self.context_manager.device.has_battery():
                # Telemetry missing: strictly do not invent a percentage!
                elapsed = (time.time() - start_time) * 1000
                return Model10Output(
                    intent=IntentCategory.SYSTEM_INFORMATION.value,
                    goal=intent_analysis.goal,
                    confidence=intent_analysis.confidence,
                    requires_action=False,
                    requires_tool=False,
                    tools=[],
                    parameters={},
                    steps=[],
                    response="I don't have access to your device battery level right now.",
                    reasoning_summary="Device battery telemetry unavailable; prevented hallucination.",
                    model_version=self.MODEL_VERSION,
                    latency_ms=elapsed,
                )

        # 6. Action Planning
        steps_text: List[str] = []
        structured_steps: List[AgentStep] = []
        if requires_action:
            structured_steps = await self.planner.build_model_plan(
                goal=intent_analysis.goal,
                intent=intent_analysis.category.value,
                parameters=intent_analysis.parameters,
                available_tools=selected_tools,
                context=self.context_manager.device.to_summary(),
            )
            steps_text = [f"{s.step_index}. {s.description}" for s in structured_steps]

        # 7. Formulate Natural Response
        if requires_action:
            # Produce interim polite acknowledgment before execution
            response_text = self.response_engine.generate_interim_acknowledgment(
                goal=intent_analysis.goal,
                intent=intent_analysis.category.value,
                parameters=intent_analysis.parameters,
            )
        else:
            # Pure conversational or knowledge inquiry
            if intent_analysis.category == IntentCategory.CONVERSATION:
                response_text = self.response_engine.generate_greeting()
            else:
                # Query routed model for knowledge/coding answer
                try:
                    sys_prompt = "You are ALONE ALONE Brain, an intelligent personal AI assistant. Provide concise, clear, accurate answers."
                    llm_resp = await self.router.generate(
                        prompt=effective_query,
                        task_type=TaskType.CHAT,
                        system_prompt=sys_prompt,
                    )
                    response_text = llm_resp.content.strip()
                except Exception as e:
                    logger.warning("Router generation fallback: %s", e)
                    response_text = f"I understand your query: \"{clean_input}\"."

        # Record assistant response in conversation context
        self.context_manager.record_assistant_turn(response_text, intent=intent_analysis.category.value)

        elapsed_ms = (time.time() - start_time) * 1000
        return Model10Output(
            intent=intent_analysis.category.value,
            goal=intent_analysis.goal,
            confidence=intent_analysis.confidence,
            requires_action=requires_action,
            requires_tool=requires_tool,
            tools=selected_tools,
            parameters=intent_analysis.parameters,
            steps=steps_text,
            structured_steps=structured_steps,
            response=response_text,
            reasoning_summary=f"Categorized as {intent_analysis.category.value} with confidence {intent_analysis.confidence:.2f}",
            model_version=self.MODEL_VERSION,
            provider=self.config.default_provider,
            model_name=self.config.ollama_model,
            latency_ms=elapsed_ms,
        )

    def step(
        self,
        observation: ObservationState,
        current_plan: List[AgentStep],
        step_index: int,
    ) -> Tuple[Optional[AgentStep], Optional[str]]:
        """Advance the OBSERVE -> VERIFY -> NEXT ACTION loop."""
        if step_index >= len(current_plan):
            return None, "All planned steps completed."

        current_step = current_plan[step_index]

        # Verify condition if observation supplied
        if current_step.expected_condition and observation.raw_text:
            cond_lower = current_step.expected_condition.lower()
            obs_lower = observation.raw_text.lower()
            # Basic condition check
            matched = any(token in obs_lower for token in cond_lower.split() if len(token) > 3)
            current_step.verified = matched
            if not matched:
                logger.info("Observation pending condition: %s", current_step.expected_condition)

        current_step.executed = True
        next_step = current_plan[step_index + 1] if step_index + 1 < len(current_plan) else None
        return next_step, None

    def verify_and_respond(
        self,
        goal: str,
        results: List[ActionResult],
        verification: Optional[VerificationResult] = None,
    ) -> str:
        """Produce the final completion response strictly following verified execution."""
        return self.response_engine.generate_completion_response(
            goal=goal,
            results=results,
            verification=verification,
        )

    async def stream(
        self,
        user_input: str,
        device_context: Optional[DeviceContext] = None,
    ) -> AsyncGenerator[str, None]:
        """Stream conversational tokens in real time from the routed model."""
        if device_context:
            self.context_manager.update_device_context(device_context)
        async for token in self.router.stream(
            prompt=user_input,
            task_type=TaskType.CHAT,
            system_prompt="You are ALONE ALONE Brain. Respond naturally, politely and concisely.",
        ):
            yield token
