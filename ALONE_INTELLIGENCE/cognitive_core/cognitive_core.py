"""
ALONE Universal Cognitive Core Manager.
Coordinates all 7 Cognitive Capabilities in an integrated pipeline:
1. Perception & Dialogue Context: Anaphora resolution and situational state.
2. Universal Understanding: Intent graph and semantic constraints.
3. Adaptive Reasoning: Fast, Deep, Comparative, and Planning strategies.
4. Autonomous Agent Planner: Task graphs and execution lifecycle.
5. Multi-Tier Memory: Working, Episodic, Semantic, and Project memories.
6. Verification Gate: Factuality, safety confirmation, and response format.
7. Delivery: Streams verified output to mobile UI and speech engine.
"""

import logging
import time
from dataclasses import dataclass, field
from typing import Any, Dict, List, Optional

from .adaptive_reasoner import AdaptiveReasoner, ReasoningMode, ReasoningResult
from .agent_planner import AgentPlanner, TaskPlan, TaskStatus
from .dialogue_context import DialogueState, get_dialogue_state
from .memory_system import get_memory_controller
from .universal_understanding import (
    CognitiveIntent,
    IntentGraph,
    ResponseDepth,
    UniversalUnderstandingEngine,
)
from .verification_gate import VerificationGate, VerificationResult

logger = logging.getLogger("alone.cognitive.core")


@dataclass
class CognitiveExecutionResult:
    query: str
    resolved_query: str
    intent_graph: IntentGraph
    reasoning: ReasoningResult
    verification: VerificationResult
    final_answer: str
    task_plan: Optional[TaskPlan] = None
    action: Optional[Dict[str, Any]] = None
    tool_calls: List[str] = field(default_factory=list)
    memory_hits: List[str] = field(default_factory=list)
    requires_confirmation: bool = False
    latency_ms: float = 0.0

    def to_dict(self) -> Dict[str, Any]:
        return {
            "query": self.query,
            "resolved_query": self.resolved_query,
            "intent": self.intent_graph.primary_intent.value,
            "response_depth": self.intent_graph.response_depth.value,
            "final_answer": self.final_answer,
            "reasoning_mode": self.reasoning.mode.value,
            "is_verified": self.verification.is_verified,
            "action": self.action,
            "tool_calls": self.tool_calls,
            "memory_hits": self.memory_hits,
            "requires_confirmation": self.requires_confirmation,
            "latency_ms": round(self.latency_ms, 2),
            "intent_graph": self.intent_graph.to_dict(),
            "task_plan": self.task_plan.to_dict() if self.task_plan else None,
        }


class AloneCognitiveCore:
    """
    JARVIS-Style Cognitive AI Core for ALONE.
    """

    @classmethod
    def process(
        cls,
        query: str,
        session_id: str = "default_session",
        user_id: Optional[str] = None,
        screen_context: Optional[str] = None,
        conversation_history: Optional[List[Dict[str, str]]] = None,
    ) -> CognitiveExecutionResult:
        t0 = time.time()
        context = get_dialogue_state(session_id=session_id, user_id=user_id)
        if conversation_history:
            context.hydrate_from_history(conversation_history)

        memory_ctrl = get_memory_controller()

        # Phase 1: Reference Resolution & Situational Awareness
        resolved_q, ref_note = context.resolve_references(query)

        # Phase 2: Universal Understanding & Intent Graph
        active_ctx = {
            "active_subject": context.active_subject,
            "active_entities": context.active_entities,
            "session_id": session_id,
            "user_id": user_id,
        }
        intent_graph = UniversalUnderstandingEngine.parse(resolved_q, active_context=active_ctx)

        # Phase 3: Memory Recall
        mem_hits = memory_ctrl.recall(resolved_q, user_id=user_id)

        # Phase 4: Adaptive Reasoning
        reasoning_res = AdaptiveReasoner.reason(intent_graph, context)

        # Phase 5: Autonomous Task Planning (if action/task required)
        task_plan = None
        action_payload = None
        tool_calls = []

        if intent_graph.is_action_request or intent_graph.requires_tools:
            task_plan = AgentPlanner.create_plan(intent_graph, context)
            tool_calls = [n.tool for n in task_plan.nodes]

            # Construct mobile-executable action payload
            if intent_graph.primary_intent == CognitiveIntent.APP_COMMAND:
                app_target = intent_graph.entities[0].name if intent_graph.entities else "app"
                action_payload = {
                    "type": "OPEN_APPLICATION",
                    "target": app_target,
                    "parameters": {"app": app_target},
                    "spoken_ack": f"Opening {app_target.capitalize()} for you."
                }
            elif intent_graph.primary_intent == CognitiveIntent.DEVICE_COMMAND:
                action_payload = {
                    "type": "SET_FLASHLIGHT",
                    "target": "flashlight",
                    "parameters": {"state": "on"},
                    "spoken_ack": "Turning on flashlight."
                }
            elif intent_graph.primary_intent == CognitiveIntent.GITHUB_TASK:
                action_payload = {
                    "type": "SYNC_GITHUB_REPOS",
                    "target": "arc-cloud-cli",
                    "parameters": {"action": "inspect"},
                    "spoken_ack": "Inspecting repository arc-cloud-cli."
                }

        # Phase 6: Verification & Safety Gate
        raw_output = reasoning_res.conclusion
        verification_res = VerificationGate.verify(raw_output, intent_graph, task_plan)
        final_answer = verification_res.final_output

        # Phase 6b: Independent 10-Point Response Validator Gate
        from .response_validator import IndependentResponseValidator
        val_report = IndependentResponseValidator.validate(
            candidate_text=final_answer,
            query=query,
            intent=intent_graph.primary_intent.value,
            entity=intent_graph.entities[0].name if intent_graph.entities else context.active_subject,
            attribute=intent_graph.entities[0].attributes.get("requested_attribute") if intent_graph.entities else None,
            expected_depth=intent_graph.response_depth.value,
            requires_confirmation=intent_graph.requires_confirmation or (task_plan.requires_confirmation if task_plan else False),
        )
        final_answer = val_report.sanitized_response

        # Phase 7: Record Episode & Update Dialogue State
        entity_names = [e.name for e in intent_graph.entities]
        context.add_turn(
            role="user",
            content=query,
            intent=intent_graph.primary_intent.value,
            entities=entity_names
        )
        context.add_turn(
            role="assistant",
            content=final_answer,
            intent=intent_graph.primary_intent.value,
            entities=entity_names
        )

        latency = (time.time() - t0) * 1000.0

        return CognitiveExecutionResult(
            query=query,
            resolved_query=resolved_q,
            intent_graph=intent_graph,
            reasoning=reasoning_res,
            verification=verification_res,
            final_answer=final_answer,
            task_plan=task_plan,
            action=action_payload,
            tool_calls=tool_calls,
            memory_hits=mem_hits,
            requires_confirmation=intent_graph.requires_confirmation or (task_plan.requires_confirmation if task_plan else False),
            latency_ms=latency
        )
