"""
Stone Master Prompt Analyzer
============================
Integrates normalization, intent classification, entity extraction, reference resolution,
ambiguity checking, knowledge requirements, and reasoning routing (Sections 1, 3, 5-14, 17-20).
"""

from typing import Dict, Any, Optional
from datetime import datetime, timezone

from backend.stone.prompting.schemas import (
    StonePrompt, ProjectContext
)
from backend.stone.prompting.normalizer import PromptNormalizer
from backend.stone.prompting.classifier import IntentClassifier
from backend.stone.prompting.knowledge.entities import EntityExtractor
from backend.stone.prompting.knowledge.graph import ReferenceResolver, default_knowledge_graph
from backend.stone.prompting.knowledge_analyzer import KnowledgeAnalyzer
from backend.stone.prompting.constraint_parser import ConstraintParser
from backend.stone.prompting.ambiguity import AmbiguityEngine
from backend.stone.prompting.reasoning_router import ReasoningRouter
from backend.stone.prompting.policies import PromptPolicyGuard


class PromptAnalyzer:
    """Master analyzer translating raw input into the canonical StonePrompt object."""

    @classmethod
    def analyze(
        cls,
        raw_input: str,
        user_id: str = "default_user",
        conversation_id: str = "default_conv",
        context: Optional[Dict[str, Any]] = None,
        project_context: Optional[ProjectContext] = None,
        screen_context: Optional[Dict[str, Any]] = None
    ) -> StonePrompt:
        """
        Executes the full pipeline:
        RAW INPUT -> NORMALIZE -> RESOLVE REFERENCES -> CLASSIFY INTENT ->
        ANALYZE KNOWLEDGE -> PARSE CONSTRAINTS -> DETECT AMBIGUITY -> ROUTE REASONING.
        """
        raw_clean = (raw_input or "").strip()

        # 1. Security & Prompt Injection check (Section 29)
        is_safe, injection_detected, sec_reason = PromptPolicyGuard.evaluate_prompt_safety(raw_clean)

        # 2. Input Normalization & Language Intelligence (Sections 5 & 20)
        normalized_text, detected_lang, lang_meta = PromptNormalizer.normalize(raw_clean, context)

        # 3. Reference & Pronoun Resolution (Section 7 & 34)
        resolved_text, resolved_ent, resolved_attr = ReferenceResolver.resolve_reference(
            normalized_text, context, default_knowledge_graph
        )

        # 4. Intent Classification & Follow-up detection (Section 6 & 7)
        intent, intent_conf, follow_up_meta = IntentClassifier.classify(raw_clean, resolved_text, context)

        # 5. Entity & Topic Extraction (Section 14)
        extracted_entities = [e.name for e in EntityExtractor.extract_entities(resolved_text)]
        if resolved_ent and resolved_ent not in extracted_entities:
            extracted_entities.append(resolved_ent)

        topics = []
        if follow_up_meta.get("parent_topic"):
            topics.append(follow_up_meta["parent_topic"])
        if resolved_ent:
            topics.append(resolved_ent)

        # 6. Ambiguity Analysis (Section 24)
        is_ambiguous, clarification_prompt, candidates = AmbiguityEngine.analyze_ambiguity(raw_clean, context)

        # 7. Knowledge Requirements, Depth & Freshness (Sections 9, 10, 11, 12)
        k_reqs, k_depth, freshness, req_sources = KnowledgeAnalyzer.analyze_requirements(
            resolved_text, intent.value, context
        )

        # 8. Constraint Parsing & Response Specification (Sections 18 & 19)
        constraints, response_spec = ConstraintParser.parse_constraints(raw_clean, detected_lang)

        # 9. Reasoning Strategy & Execution Engines Routing (Section 17)
        strategy, engine_flags, suggested_tools = ReasoningRouter.route(
            intent, [r.value for r in k_reqs], k_depth.value, constraints
        )

        # 10. Assemble Canonical StonePrompt Object (Section 3)
        return StonePrompt(
            user_id=user_id,
            conversation_id=conversation_id,
            raw_input=raw_clean,
            normalized_input=resolved_text,
            intent=intent.value,
            intent_confidence=intent_conf,
            task_type="action" if engine_flags["agent_required"] else "informational",
            entities=extracted_entities,
            topics=topics,
            context=context or {},
            project_context=project_context,
            knowledge_requirements=[r.value for r in k_reqs],
            knowledge_depth=k_depth.value,
            information_freshness=freshness.value,
            required_sources=[s.value for s in req_sources],
            constraints=constraints,
            output_preferences={"language": detected_lang, "format": response_spec.format},
            response_spec=response_spec,
            reasoning_strategy=strategy.value,
            tool_requirements=suggested_tools,
            research_required=engine_flags["research_required"],
            vision_required=engine_flags["vision_required"],
            agent_required=engine_flags["agent_required"],
            memory_required=engine_flags["memory_required"],
            ambiguity={
                "is_ambiguous": is_ambiguous,
                "clarification_prompt": clarification_prompt,
                "targets": candidates
            },
            safety_level="safe" if is_safe else "untrusted",
            prompt_injection_detected=injection_detected,
            created_at=datetime.now(timezone.utc)
        )
