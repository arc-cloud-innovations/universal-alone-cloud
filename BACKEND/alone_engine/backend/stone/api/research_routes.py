"""FastAPI REST routes for Stone Research Core 1.1 (Section 34).

Supports:
- POST /api/stone/research
- GET  /api/stone/research/{research_id}
- GET  /api/stone/research
- POST /api/stone/research/{research_id}/continue
- POST /api/stone/context/analyze
- GET  /api/stone/conversations/{conversation_id}/context
"""
import logging
from typing import Optional, List, Dict, Any
from fastapi import APIRouter, HTTPException, Query
from pydantic import BaseModel, Field

from backend.stone.core.research_engine import StoneResearchEngine
from backend.stone.storage.repository import StoneResearchRepository
from backend.stone.schemas.answer import ResearchResponse

logger = logging.getLogger(__name__)

router = APIRouter(prefix="/api/stone", tags=["stone_research"])

# Default engine and repo instances
engine = StoneResearchEngine()
repo = StoneResearchRepository()


class ResearchRequest(BaseModel):
    question: str = Field(..., description="The query or topic to research")
    conversation_id: Optional[str] = Field("default", description="Conversation thread identifier")
    depth: Optional[str] = Field("standard", description="Research depth: quick, standard, or deep")


class ContinueResearchRequest(BaseModel):
    message: str = Field(..., description="The follow-up question or expansion instruction")
    conversation_id: Optional[str] = Field(None, description="Optional conversation ID override")


class ContextAnalyzeRequest(BaseModel):
    message: str = Field(..., description="User message to analyze in context")
    conversation_id: Optional[str] = Field("default", description="Conversation ID")


# --- Research Endpoints ---

@router.post("/research", response_model=ResearchResponse)
async def conduct_research(req: ResearchRequest) -> ResearchResponse:
    """Executes an autonomous research session and returns verified answers with citations."""
    try:
        response = await engine.research(
            question=req.question,
            conversation_id=req.conversation_id or "default",
            depth=req.depth or "standard",
        )
        repo.save_session(response)
        return response
    except Exception as e:
        logger.error(f"Stone research failed for '{req.question}': {e}", exc_info=True)
        raise HTTPException(status_code=500, detail=f"Research execution failed: {str(e)}")


@router.post("/research/{research_id}/continue", response_model=ResearchResponse)
async def continue_research_session(
    research_id: str,
    req: ContinueResearchRequest,
) -> ResearchResponse:
    """Continues an existing research session with conversational continuity (Section 22, 23)."""
    try:
        response = await engine.continue_research(
            research_id=research_id,
            message=req.message,
            conversation_id=req.conversation_id,
        )
        repo.save_session(response)
        return response
    except Exception as e:
        logger.error(f"Continuation failed for session {research_id}: {e}", exc_info=True)
        raise HTTPException(status_code=500, detail=f"Continuation failed: {str(e)}")


@router.get("/research/{research_id}", response_model=ResearchResponse)
async def get_research_result(research_id: str) -> ResearchResponse:
    """Retrieves a previously completed research session by its unique ID."""
    session = repo.get_session(research_id)
    if not session:
        raise HTTPException(status_code=404, detail=f"Research session {research_id} not found")
    return session


@router.get("/research", response_model=List[Dict[str, Any]])
async def list_recent_research(
    limit: int = Query(default=20, ge=1, le=100)
) -> List[Dict[str, Any]]:
    """Lists recent research sessions."""
    return repo.list_recent_sessions(limit=limit)


# --- Context & Memory Endpoints (Section 34) ---

@router.post("/context/analyze")
async def analyze_context(req: ContextAnalyzeRequest) -> Dict[str, Any]:
    """Analyzes a message in conversation context, resolving pronouns, entities, and follow-up intent."""
    try:
        stone_ctx = await engine.context_engine.analyze_context(
            question=req.message,
            conversation_id=req.conversation_id or "default",
        )
        return {
            "conversation_id": stone_ctx.conversation_id,
            "user_question": stone_ctx.user_question,
            "normalized_question": stone_ctx.normalized_question,
            "follow_up_type": stone_ctx.follow_up_type.value,
            "resolved_entity": stone_ctx.resolved_entity,
            "primary_topic": stone_ctx.primary_topic,
            "resolved_focus": stone_ctx.resolved_focus,
            "needs_clarification": stone_ctx.needs_clarification,
            "clarification_prompt": stone_ctx.clarification_prompt,
        }
    except Exception as e:
        logger.error(f"Context analysis failed: {e}", exc_info=True)
        raise HTTPException(status_code=500, detail=f"Context analysis failed: {str(e)}")


@router.get("/conversations/{conversation_id}/context")
async def get_conversation_context(conversation_id: str) -> Dict[str, Any]:
    """Retrieves compact conversation context representation (Section 10)."""
    return engine.conversation_memory.get_compact_context(conversation_id)
