"""
STONE 1.0 High-Performance REST API Routes.
Exposes:
- POST /stone/chat
- POST /stone/search
- POST /stone/deep-search
- POST /stone/research
- POST /stone/deep-research
- POST /stone/route
- POST /stone/stream
"""

from fastapi import APIRouter, HTTPException
from fastapi.responses import StreamingResponse
from pydantic import BaseModel, Field
from typing import List, Dict, Any, Optional

from brain.schemas.stone.models import IntelligenceMode, ResearchBudget
from brain.stone.stone_core import StoneIntelligenceEngine

router = APIRouter(prefix="/stone", tags=["STONE 1.0"])
_stone_engine = StoneIntelligenceEngine()


class QueryRequest(BaseModel):
    query: str
    context: Optional[str] = None


class ResearchApiRequest(BaseModel):
    query: str
    budget: Optional[str] = "MEDIUM"


class RouteApiRequest(BaseModel):
    query: str


@router.post("/route")
def stone_route(req: RouteApiRequest):
    mode = _stone_engine.router.route(req.query)
    level = _stone_engine.router.determine_reasoning_level(mode, req.query)
    return {
        "query": req.query,
        "mode": mode.value,
        "reasoning_level": level.value,
        "model": "Stone 1.0"
    }


@router.post("/chat")
async def stone_chat(req: QueryRequest):
    res = await _stone_engine.execute(req.query, explicit_mode=IntelligenceMode.CHAT, context=req.context)
    return res.model_dump()


@router.post("/search")
async def stone_search(req: QueryRequest):
    res = await _stone_engine.execute(req.query, explicit_mode=IntelligenceMode.SEARCH)
    return res.model_dump()


@router.post("/deep-search")
async def stone_deep_search(req: QueryRequest):
    res = await _stone_engine.execute(req.query, explicit_mode=IntelligenceMode.DEEP_SEARCH)
    return res.model_dump()


@router.post("/research")
async def stone_research(req: ResearchApiRequest):
    res = await _stone_engine.execute(req.query, explicit_mode=IntelligenceMode.RESEARCH)
    return res.model_dump()


@router.post("/deep-research")
async def stone_deep_research(req: ResearchApiRequest):
    res = await _stone_engine.execute(req.query, explicit_mode=IntelligenceMode.DEEP_RESEARCH)
    return res.model_dump()


@router.post("/stream")
async def stone_stream(req: QueryRequest):
    async def token_generator():
        res = await _stone_engine.execute(req.query, context=req.context)
        for token in res.answer.split(" "):
            yield token + " "

    return StreamingResponse(token_generator(), media_type="text/plain")
