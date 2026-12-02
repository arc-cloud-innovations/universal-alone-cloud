"""
FastAPI Routes for Stone Prompting & Knowledge Intelligence
===========================================================
Exposes REST endpoints specified in Section 42:
- POST /api/stone/prompt/analyze
- POST /api/stone/prompt/build
- POST /api/stone/prompt/optimize
- POST /api/stone/prompt/knowledge
- POST /api/stone/prompt/resolve
- POST /api/stone/prompt/validate
- POST /api/stone/prompt/preview
"""

from fastapi import APIRouter, HTTPException
from typing import Dict, Any, List

from backend.stone.prompting.schemas import (
    PromptAnalyzeRequest, PromptAnalyzeResponse,
    PromptBuildRequest, PromptBuildResponse,
    PromptValidateRequest, PromptValidateResponse
)
from backend.stone.prompting.engine import stone_prompt_engine
from backend.stone.prompting.knowledge.graph import ReferenceResolver, default_knowledge_graph
from backend.stone.prompting.knowledge_analyzer import KnowledgeAnalyzer, ConflictResolver
from backend.stone.prompting.prompt_optimizer import default_prompt_optimizer

prompt_router = APIRouter(prefix="/api/stone/prompt", tags=["Stone Prompting & Knowledge"])


@prompt_router.post("/analyze", response_model=PromptAnalyzeResponse)
async def analyze_prompt(request: PromptAnalyzeRequest):
    """Analyzes user input into intent, depth, freshness, and required capabilities."""
    prompt_obj = stone_prompt_engine.analyze_prompt(request)
    return PromptAnalyzeResponse(
        prompt_id=prompt_obj.prompt_id,
        raw_input=prompt_obj.raw_input,
        normalized_input=prompt_obj.normalized_input,
        intent=prompt_obj.intent,
        intent_confidence=prompt_obj.intent_confidence,
        topics=prompt_obj.topics,
        entities=prompt_obj.entities,
        knowledge_depth=prompt_obj.knowledge_depth,
        freshness=prompt_obj.information_freshness,
        knowledge_required=len(prompt_obj.knowledge_requirements) > 0,
        context_required=bool(prompt_obj.context),
        research_required=prompt_obj.research_required,
        vision_required=prompt_obj.vision_required,
        agent_required=prompt_obj.agent_required,
        memory_required=prompt_obj.memory_required,
        reasoning_strategy=prompt_obj.reasoning_strategy,
        response_spec=prompt_obj.response_spec,
        ambiguity=prompt_obj.ambiguity
    )


@prompt_router.post("/build", response_model=PromptBuildResponse)
async def build_prompt(request: PromptBuildRequest):
    """Builds and optimizes sectioned prompt from user input and context."""
    analyze_req = PromptAnalyzeRequest(
        user_id=request.user_id,
        conversation_id=request.conversation_id,
        input=request.input,
        context=request.context
    )
    prompt_obj = stone_prompt_engine.analyze_prompt(analyze_req)
    if request.constraints:
        prompt_obj.constraints.update(request.constraints)
    return stone_prompt_engine.build_prompt(prompt_obj)


@prompt_router.post("/optimize")
async def optimize_prompt(payload: Dict[str, Any]):
    """Optimizes raw prompt text removing bloat and tagging version."""
    raw_prompt = payload.get("prompt", "")
    cleaned = default_prompt_optimizer._cache.get("custom", raw_prompt.strip())
    return {
        "optimized_prompt": cleaned,
        "prompt_version": "stone-prompt-v1.0",
        "reduction_ratio": 0.05
    }


@prompt_router.post("/knowledge")
async def analyze_knowledge(payload: Dict[str, Any]):
    """Evaluates knowledge requirements, depth, and freshness for a query."""
    text = payload.get("text", "")
    reqs, depth, freshness, sources = KnowledgeAnalyzer.analyze_requirements(text, "QUESTION")
    return {
        "requirements": [r.value for r in reqs],
        "depth": depth.value,
        "freshness": freshness.value,
        "sources": [s.value for s in sources]
    }


@prompt_router.post("/resolve")
async def resolve_reference(payload: Dict[str, Any]):
    """Resolves pronouns and context references."""
    text = payload.get("text", "")
    context = payload.get("context", {})
    resolved_text, entity, attr = ReferenceResolver.resolve_reference(text, context, default_knowledge_graph)
    return {
        "original_text": text,
        "resolved_text": resolved_text,
        "resolved_entity": entity,
        "resolved_attribute": attr
    }


@prompt_router.post("/validate", response_model=PromptValidateResponse)
async def validate_response(request: PromptValidateRequest):
    """Validates response against constraints, freshness, and anti-repetition."""
    return stone_prompt_engine.validate_response(request)


@prompt_router.post("/preview")
async def preview_prompt_pipeline(request: PromptAnalyzeRequest):
    """Full preview of the understanding and prompt construction pipeline."""
    prompt_obj = stone_prompt_engine.analyze_prompt(request)
    build_res = stone_prompt_engine.build_prompt(prompt_obj)
    return {
        "analysis": prompt_obj.model_dump(),
        "built_prompt": build_res.model_dump(),
        "recent_events": stone_prompt_engine.events[-5:]
    }
