"""
Stone Master Prompting & Knowledge Intelligence Engine
======================================================
Unified entry point for prompt understanding, context selection, knowledge routing,
prompt building, optimization, and response validation (Sections 1, 4, 42, 43, 60, 61).
"""

from typing import Dict, Any, Optional, List
from datetime import datetime, timezone

from backend.stone.prompting.schemas import (
    StonePrompt,
    PromptAnalyzeRequest,
    PromptAnalyzeResponse,
    PromptBuildRequest,
    PromptBuildResponse,
    PromptValidateRequest,
    PromptValidateResponse,
    ProjectContext
)
from backend.stone.prompting.analyzer import PromptAnalyzer
from backend.stone.prompting.context_builder import ContextBuilder
from backend.stone.prompting.prompt_builder import PromptBuilder
from backend.stone.prompting.prompt_optimizer import default_prompt_optimizer
from backend.stone.prompting.validator import FinalAnswerValidator


class StonePromptEngine:
    """Master orchestrator for the Prompting & Knowledge Intelligence Layer."""

    def __init__(self):
        self.optimizer = default_prompt_optimizer
        self.events: List[Dict[str, Any]] = []

    def record_event(self, event_type: str, message: str, metadata: Optional[Dict[str, Any]] = None) -> None:
        """Records streamed lifecycle events (Section 43)."""
        self.events.append({
            "type": event_type,
            "message": message,
            "metadata": metadata or {},
            "timestamp": datetime.now(timezone.utc).isoformat()
        })

    def analyze_prompt(self, request: PromptAnalyzeRequest) -> StonePrompt:
        """Analyzes user request into a canonical StonePrompt."""
        self.record_event("prompt.received", f"Analyzing prompt: '{request.input}'")

        # Project Context reconstruction if present
        proj = None
        if request.project_context:
            proj = ProjectContext(**request.project_context)

        # Context structuring
        built_ctx = ContextBuilder.build_context(
            text=request.input,
            active_context=request.context,
            project_context=proj
        )

        prompt_obj = PromptAnalyzer.analyze(
            raw_input=request.input,
            user_id=request.user_id,
            conversation_id=request.conversation_id,
            context=built_ctx,
            project_context=proj,
            screen_context=request.screen_context
        )

        self.record_event("prompt.normalized", f"Normalized prompt: '{prompt_obj.normalized_input}'")
        self.record_event("intent.detected", f"Intent: {prompt_obj.intent} (Confidence: {prompt_obj.intent_confidence})")
        self.record_event("knowledge.analyzed", f"Depth: {prompt_obj.knowledge_depth}, Freshness: {prompt_obj.information_freshness}")

        if prompt_obj.research_required:
            self.record_event("knowledge.required", "External deep research required")

        return prompt_obj

    def build_prompt(self, prompt_obj: StonePrompt) -> PromptBuildResponse:
        """Assembles and optimizes structured sections for model execution."""
        sections = PromptBuilder.build_prompt_sections(prompt_obj)
        full_text = PromptBuilder.assemble_full_prompt(prompt_obj)
        optimized = self.optimizer.optimize(prompt_obj)

        self.record_event("prompt.built", "Constructed sectioned prompt")
        self.record_event("prompt.optimized", f"Prompt optimized (Version: {prompt_obj.prompt_version})")

        token_est = int(len(optimized.split()) * 1.3)
        return PromptBuildResponse(
            prompt_id=prompt_obj.prompt_id,
            generated_prompt=optimized,
            sections=sections,
            prompt_version=prompt_obj.prompt_version,
            token_estimate=token_est
        )

    def validate_response(self, request: PromptValidateRequest) -> PromptValidateResponse:
        """Validates output quality, instruction compliance, and anti-repetition prior to sending."""
        self.record_event("response.validating", "Running response quality check")

        is_valid, score, issues = FinalAnswerValidator.validate(
            user_request=request.user_request,
            generated_response=request.generated_response,
            context=request.context
        )

        overlap = 0.0
        if request.context and request.context.get("previous_answer"):
            from backend.stone.prompting.quality import ResponseOverlapDetector
            overlap = ResponseOverlapDetector.calculate_overlap(
                request.generated_response, str(request.context["previous_answer"])
            )

        self.record_event("response.completed", f"Validation score: {round(score, 2)}, Valid: {is_valid}")

        return PromptValidateResponse(
            valid=is_valid,
            score=round(score, 2),
            relevance=1.0 if is_valid else 0.5,
            correctness=1.0 if not issues else 0.7,
            repetition_detected=overlap > 0.85,
            overlap_ratio=round(overlap, 3),
            safety_violations=[],
            recommendation="Pass" if is_valid else f"Review issues: {', '.join(issues)}"
        )


# Global singleton instance
stone_prompt_engine = StonePromptEngine()
