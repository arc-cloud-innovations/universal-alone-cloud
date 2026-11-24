"""Service layer connecting /api/v1/rag routes to Neural Engine & Supabase."""

from typing import Optional
from neural_engine import (
    NeuralEncoder,
    VectorRetriever,
    PastPresentAnalyzer,
    FutureDecisionForecaster,
)
from .rag_schemas import (
    RAGIngestRequest,
    RAGIngestResponse,
    RAGAnalyzeRequest,
    RAGAnalyzeResponse,
    RAGPredictRequest,
    RAGPredictResponse,
    RAGHistoryResponse,
)


class RAGService:
    """Orchestrates validated requests through neural_engine and Supabase."""

    @staticmethod
    def ingest(req: RAGIngestRequest) -> RAGIngestResponse:
        res = VectorRetriever.ingest(
            user_id=req.user_id,
            action_name=req.action_name,
            content=req.content,
            repository_full_name=req.repository_full_name,
            category=req.category,
            success_score=req.success_score,
            metadata=req.metadata,
        )
        return RAGIngestResponse(
            success=True,
            saved=int(res.get("saved", 0)),
            chunks=int(res.get("chunks", 0)),
            pgvector=bool(res.get("pgvector", False)),
        )

    @staticmethod
    def analyze(req: RAGAnalyzeRequest) -> RAGAnalyzeResponse:
        res = PastPresentAnalyzer.analyze(
            user_id=req.user_id,
            query=req.query,
            repository_full_name=req.repository_full_name,
        )
        return RAGAnalyzeResponse(**res)

    @staticmethod
    def predict(req: RAGPredictRequest) -> RAGPredictResponse:
        res = FutureDecisionForecaster.predict(
            user_id=req.user_id,
            goal=req.goal,
            repository_full_name=req.repository_full_name,
            top_k=req.top_k,
        )
        return RAGPredictResponse(**res)

    @staticmethod
    def history(
        user_id: str,
        query: str = "movement",
        repository_full_name: Optional[str] = None,
        since_iso: Optional[str] = None,
        until_iso: Optional[str] = None,
        limit: int = 10,
    ) -> RAGHistoryResponse:
        memories = VectorRetriever.search(
            user_id=user_id,
            query=query,
            repository_full_name=repository_full_name,
            since_iso=since_iso,
            until_iso=until_iso,
            top_k=limit,
        )
        return RAGHistoryResponse(success=True, count=len(memories), memories=memories)

    @staticmethod
    def health() -> dict:
        return {
            "status": "ok",
            "layer": "neural_rag_v1",
            "embedding_dims": NeuralEncoder.VECTOR_DIMS,
        }

