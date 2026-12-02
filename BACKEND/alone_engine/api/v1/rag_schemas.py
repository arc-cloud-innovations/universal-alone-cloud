"""Strict Pydantic validation schemas matching shared/data_contracts.json."""

from typing import Any, Dict, List, Optional
from pydantic import BaseModel, Field


class RAGIngestRequest(BaseModel):
    user_id: str = Field(..., min_length=1, max_length=128)
    action_name: str = Field(..., min_length=1, max_length=160)
    content: str = Field(..., min_length=1, max_length=20000)
    repository_full_name: Optional[str] = Field(default=None, max_length=200)
    category: str = Field(default="MOVEMENT", min_length=1, max_length=64)
    success_score: float = Field(default=1.0, ge=0.0, le=1.0)
    metadata: Dict[str, Any] = Field(default_factory=dict)


class RAGIngestResponse(BaseModel):
    success: bool = True
    saved: int
    chunks: int
    pgvector: bool


class RAGAnalyzeRequest(BaseModel):
    user_id: str = Field(..., min_length=1, max_length=128)
    query: str = Field(..., min_length=1, max_length=2000)
    repository_full_name: Optional[str] = Field(default=None, max_length=200)
    top_k: int = Field(default=5, ge=1, le=25)


class RAGAnalyzeResponse(BaseModel):
    success: bool
    present_count: int
    past_count: int
    present_avg_score: float
    past_avg_score: float
    memories: List[Dict[str, Any]] = Field(default_factory=list)
    summary: str


class RAGPredictRequest(BaseModel):
    user_id: str = Field(..., min_length=1, max_length=128)
    goal: str = Field(..., min_length=1, max_length=2000)
    repository_full_name: Optional[str] = Field(default=None, max_length=200)
    top_k: int = Field(default=5, ge=1, le=25)


class RAGPredictResponse(BaseModel):
    success: bool
    goal: str
    repository_full_name: Optional[str] = None
    confidence: float
    risk_signal: str
    recommendation: str
    evidence_count: int
    present_avg_score: float
    past_avg_score: float
    supporting_memories: List[Dict[str, Any]] = Field(default_factory=list)


class RAGHistoryResponse(BaseModel):
    success: bool = True
    count: int
    memories: List[Dict[str, Any]] = Field(default_factory=list)

