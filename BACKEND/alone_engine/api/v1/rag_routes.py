"""FastAPI routes for ALONE Neural RAG Layer (/api/v1/rag/*)."""

from typing import Optional
from fastapi import APIRouter, Query
from .rag_schemas import (
    RAGIngestRequest,
    RAGIngestResponse,
    RAGAnalyzeRequest,
    RAGAnalyzeResponse,
    RAGPredictRequest,
    RAGPredictResponse,
    RAGHistoryResponse,
)
from .rag_services import RAGService

router = APIRouter(prefix="/api/v1/rag", tags=["Neural RAG"])


@router.get("/health")
async def rag_health():
    return RAGService.health()


@router.post("/ingest", response_model=RAGIngestResponse)
async def rag_ingest(payload: RAGIngestRequest):
    return RAGService.ingest(payload)


@router.post("/analyze", response_model=RAGAnalyzeResponse)
async def rag_analyze(payload: RAGAnalyzeRequest):
    return RAGService.analyze(payload)


@router.post("/predict", response_model=RAGPredictResponse)
async def rag_predict(payload: RAGPredictRequest):
    return RAGService.predict(payload)


@router.get("/history", response_model=RAGHistoryResponse)
async def rag_history(
    user_id: str = Query(..., min_length=1),
    query: str = Query(default="movement"),
    repository_full_name: Optional[str] = Query(default=None),
    since_iso: Optional[str] = Query(default=None),
    until_iso: Optional[str] = Query(default=None),
    limit: int = Query(default=10, ge=1, le=25),
):
    return RAGService.history(
        user_id=user_id,
        query=query,
        repository_full_name=repository_full_name,
        since_iso=since_iso,
        until_iso=until_iso,
        limit=limit,
    )

