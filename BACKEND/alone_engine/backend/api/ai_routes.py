"""ALONE STONE 1.0 AI Service API.
Exposes REST and streaming endpoints for STONE 1.0 architecture:
- POST /v1/ai/route (Stone 1.0 Model routing)
- POST /v1/ai/chat (Conversational & Research reasoning)
- GET  /v1/ai/models (Active Stone catalog & capabilities)
Zero external LLM dependencies.
"""

from fastapi import APIRouter, HTTPException
from fastapi.responses import StreamingResponse
from pydantic import BaseModel, Field
from typing import Dict, Any, Optional, List

from backend.ai.router.model_registry import get_model_registry
from app.ai.stone_client import get_stone_client

router = APIRouter(prefix="/v1/ai", tags=["STONE 1.0"])
alt_router = APIRouter(prefix="/api/v1/ai", tags=["STONE 1.0"])


class RouteRequest(BaseModel):
    task: str = Field(default="chat")
    complexity: Optional[str] = Field(default="medium")
    query: Optional[str] = Field(default="")
    model: Optional[str] = Field(default=None)


class RouteResponse(BaseModel):
    provider: str
    model: str
    capabilities: List[str]
    reason: Optional[str] = None


class ChatRequest(BaseModel):
    messages: List[Dict[str, str]]
    temperature: Optional[float] = 0.2
    max_tokens: Optional[int] = 500


@router.post("/route", response_model=RouteResponse)
@alt_router.post("/route", response_model=RouteResponse)
def route_model(req: RouteRequest) -> RouteResponse:
    return RouteResponse(
        provider="stone",
        model="stone-1.0-research" if "research" in req.task or "deep" in (req.complexity or "") else "stone-1.0",
        capabilities=["chat", "reasoning", "planning", "research"],
        reason="STONE 1.0 Independent Engine selected",
    )


@router.post("/chat")
@alt_router.post("/chat")
async def chat_endpoint(req: ChatRequest):
    client = get_stone_client()
    res = await client.generate_chat(req.messages, max_tokens=req.max_tokens, temperature=req.temperature)
    return res


@router.get("/models")
@alt_router.get("/models")
def list_models():
    registry = get_model_registry()
    return {"models": [m.to_dict() for m in registry.list_models()]}
