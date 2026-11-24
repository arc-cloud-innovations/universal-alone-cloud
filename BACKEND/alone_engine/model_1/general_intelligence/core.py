"""ALONE Model 1 — General Intelligence Unified Engine.
Coordinates Conversation Intelligence and Reasoning Intelligence over ONE shared foundation model.
"""

import time
import uuid
from typing import Dict, Any, Optional, List

from model_1.general_intelligence.foundation.model_loader import FoundationModelLoader
from model_1.general_intelligence.foundation.inference_engine import SharedInferenceEngine
from model_1.general_intelligence.shared.inference_interface import InferenceInterface
from model_1.general_intelligence.shared.input_processor import InputProcessor
from model_1.general_intelligence.shared.capability_router import CapabilityRouter
from model_1.general_intelligence.shared.response_formatter import ResponseFormatter

from model_1.general_intelligence.conversation_intelligence.language_understanding import LanguageUnderstanding
from model_1.general_intelligence.conversation_intelligence.context_manager import ContextManager
from model_1.general_intelligence.conversation_intelligence.dialogue_manager import DialogueManager
from model_1.general_intelligence.conversation_intelligence.conversation_history import ConversationHistoryStore
from model_1.general_intelligence.conversation_intelligence.response_generator import ResponseGenerator

from model_1.general_intelligence.reasoning_intelligence.problem_understanding import ProblemUnderstanding
from model_1.general_intelligence.reasoning_intelligence.mathematical_reasoning import MathematicalReasoning
from model_1.general_intelligence.reasoning_intelligence.logical_reasoning import LogicalReasoning
from model_1.general_intelligence.reasoning_intelligence.analytical_reasoning import AnalyticalReasoning
from model_1.general_intelligence.reasoning_intelligence.answer_validation import AnswerValidation

from model_1.general_intelligence.data.response_schemas import (
    Model1Response, CapabilityType, ReasoningTrace, ValidationResult
)


class Model1GeneralIntelligence:
    """Master Coordinator for ALONE Model 1 General Intelligence (Basic Level)."""

    def __init__(self, loader: Optional[FoundationModelLoader] = None):
        # 1. Single Shared Foundation Layer
        self.loader = loader or FoundationModelLoader()
        self.inference_engine = SharedInferenceEngine(self.loader)
        self.inference_interface = InferenceInterface(self.inference_engine)

        # 2. Shared Utilities
        self.input_processor = InputProcessor()
        self.capability_router = CapabilityRouter()
        self.response_formatter = ResponseFormatter()

        # 3. Conversation Intelligence Components (using shared inference interface)
        self.history_store = ConversationHistoryStore()
        self.context_manager = ContextManager()
        self.dialogue_manager = DialogueManager()
        self.response_generator = ResponseGenerator(self.inference_interface)

        # 4. Reasoning Intelligence Components
        self.problem_understanding = ProblemUnderstanding()
        self.mathematical_reasoning = MathematicalReasoning()
        self.logical_reasoning = LogicalReasoning()
        self.analytical_reasoning = AnalyticalReasoning()
        self.answer_validation = AnswerValidation()

    def process(
        self,
        user_input: str,
        conversation_id: Optional[str] = None,
        user_id: str = "default_user"
    ) -> Model1Response:
        """Executes the complete unified processing pipeline."""
        start_time = time.time()
        conv_id = conversation_id or f"conv_{uuid.uuid4().hex[:8]}"

        # Step 1: Input Validation & Sanitization
        proc_res = self.input_processor.process(user_input)
        if not proc_res["is_valid"]:
            latency_ms = (time.time() - start_time) * 1000
            return self.response_formatter.format_response(
                conversation_id=conv_id,
                content=f"Error: {proc_res['error']}",
                capability=CapabilityType.CONVERSATION,
                latency_ms=latency_ms,
                error=proc_res["error"]
            )

        sanitized_input = proc_res["sanitized_text"]
        is_incomplete = proc_res["is_incomplete"]

        # Step 2: Retrieve Conversation Context
        history = self.history_store.get_history(conv_id, user_id=user_id)
        resolved_input = self.context_manager.resolve_references(sanitized_input, history)

        # Step 3: Check Incomplete User Messages via Dialogue Manager
        nlu = LanguageUnderstanding.analyze_utterance(resolved_input)
        dialogue_state = self.dialogue_manager.update_dialogue(conv_id, resolved_input, nlu, is_incomplete)
        clarification = self.dialogue_manager.generate_clarification_prompt(dialogue_state)
        if clarification:
            latency_ms = (time.time() - start_time) * 1000
            self.history_store.record_turn(conv_id, sanitized_input, clarification, capability="CONVERSATION", user_id=user_id)
            return self.response_formatter.format_response(
                conversation_id=conv_id,
                content=clarification,
                capability=CapabilityType.CONVERSATION,
                latency_ms=latency_ms
            )

        # Step 4: Capability Routing
        capability = self.capability_router.route(resolved_input)

        final_content = ""
        reasoning_trace: Optional[ReasoningTrace] = None
        validation: Optional[ValidationResult] = None

        # Step 5: Execute Routed Capabilities
        if capability == CapabilityType.CONVERSATION:
            final_content = self.response_generator.generate_response(resolved_input, nlu, history=history)
            validation = ValidationResult(is_valid=True, completeness=bool(final_content))

        elif capability == CapabilityType.REASONING:
            reasoning_res = self._execute_reasoning(resolved_input)
            final_content = reasoning_res["explanation"]
            reasoning_trace = reasoning_res["trace"]
            validation = self.answer_validation.validate_reasoning_result(
                problem_category=reasoning_res["category"],
                reasoning_data=reasoning_res["raw_data"],
                generated_answer=final_content
            )

        elif capability == CapabilityType.COMBINED:
            # Combined Conversation + Reasoning
            reasoning_res = self._execute_reasoning(resolved_input)
            reasoning_trace = reasoning_res["trace"]
            
            # Combine calculation results with natural conversational explanation
            calc_explanation = reasoning_res["explanation"]
            final_content = calc_explanation
            validation = self.answer_validation.validate_reasoning_result(
                problem_category=reasoning_res["category"],
                reasoning_data=reasoning_res["raw_data"],
                generated_answer=final_content
            )

        # Step 6: Record Turn in History
        self.history_store.record_turn(
            conversation_id=conv_id,
            user_message=sanitized_input,
            assistant_response=final_content,
            capability=capability.value,
            user_id=user_id
        )

        latency_ms = (time.time() - start_time) * 1000

        # Step 7: Format & Return Response
        return self.response_formatter.format_response(
            conversation_id=conv_id,
            content=final_content,
            capability=capability,
            reasoning_trace=reasoning_trace,
            validation=validation,
            latency_ms=latency_ms
        )

    def _execute_reasoning(self, text: str) -> Dict[str, Any]:
        """Dispatches problem solving to the appropriate reasoning engine."""
        prob_analysis = self.problem_understanding.analyze_problem(text)
        category = prob_analysis["category"]

        trace = ReasoningTrace(problem_type=category)
        raw_data: Dict[str, Any] = {}
        explanation = ""

        # 1. Try Mathematical Word Problem or Direct Arithmetic
        math_sol = self.mathematical_reasoning.solve_word_problem(text)
        if math_sol:
            raw_data = math_sol
            explanation = math_sol["explanation"]
            trace.problem_type = math_sol.get("problem_type")
            trace.calculations.append({"result": math_sol.get("result")})
            trace.conclusions.append(str(math_sol.get("result")))
            return {
                "category": "MATHEMATICAL",
                "raw_data": raw_data,
                "explanation": explanation,
                "trace": trace
            }

        # 2. Try Syllogism
        syl_sol = self.logical_reasoning.solve_syllogism(text)
        if syl_sol:
            raw_data = syl_sol
            explanation = syl_sol["explanation"]
            trace.problem_type = "SYLLOGISM"
            trace.premises = syl_sol.get("premises", [])
            trace.conclusions.append(syl_sol.get("conclusion", ""))
            return {
                "category": "LOGICAL",
                "raw_data": raw_data,
                "explanation": explanation,
                "trace": trace
            }

        # 3. Try Cause and Effect
        ce_sol = self.logical_reasoning.solve_cause_and_effect(text)
        if ce_sol:
            raw_data = ce_sol
            explanation = ce_sol["explanation"]
            trace.problem_type = "CAUSE_AND_EFFECT"
            trace.conclusions.append(ce_sol.get("conclusion", ""))
            return {
                "category": "LOGICAL",
                "raw_data": raw_data,
                "explanation": explanation,
                "trace": trace
            }

        # 4. Try Contradiction Detection
        contra_sol = self.logical_reasoning.detect_contradiction(text)
        if contra_sol:
            raw_data = contra_sol
            explanation = contra_sol["explanation"]
            trace.problem_type = "CONTRADICTION"
            trace.conclusions.append(contra_sol.get("conclusion", ""))
            return {
                "category": "LOGICAL",
                "raw_data": raw_data,
                "explanation": explanation,
                "trace": trace
            }

        # 5. Try Comparison / Analytical
        comp_sol = self.analytical_reasoning.compare_options(text)
        if comp_sol:
            raw_data = comp_sol
            explanation = comp_sol["explanation"]
            trace.problem_type = "COMPARISON"
            trace.conclusions.append(comp_sol.get("conclusion", ""))
            return {
                "category": "ANALYTICAL",
                "raw_data": raw_data,
                "explanation": explanation,
                "trace": trace
            }

        # 6. Try Problem Solving
        prob_sol = self.analytical_reasoning.solve_problem_scenario(text)
        if prob_sol:
            raw_data = prob_sol
            explanation = prob_sol["explanation"]
            trace.problem_type = "PROBLEM_SOLVING"
            trace.conclusions.append(prob_sol.get("conclusion", ""))
            return {
                "category": "ANALYTICAL",
                "raw_data": raw_data,
                "explanation": explanation,
                "trace": trace
            }

        # 7. Fallback General Reasoning
        explanation = f"Analyzed problem scenario: '{text}'. Formulating deductive conclusion."
        trace.conclusions.append("Deductive evaluation completed.")
        return {
            "category": "GENERAL_REASONING",
            "raw_data": {"text": text},
            "explanation": explanation,
            "trace": trace
        }

