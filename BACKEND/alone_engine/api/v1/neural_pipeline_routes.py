"""ALONE Neural Pipeline API Routes.
Exposes dedicated POST /v1/neural/pipeline supporting both progressive SSE streaming and synchronous JSON responses.
"""

import logging
from typing import Optional
from fastapi import APIRouter, Header, Request
from fastapi.responses import StreamingResponse, JSONResponse

from core.neural_pipeline import (
    NeuralPipelineEngine,
    NeuralPipelineRequest,
    NeuralPipelineResponse
)

router = APIRouter(prefix="/v1/neural", tags=["neural_pipeline"])
logger = logging.getLogger("alone_neural_pipeline")

_neural_engine: Optional[NeuralPipelineEngine] = None

def get_engine() -> NeuralPipelineEngine:
    global _neural_engine
    if _neural_engine is None:
        _neural_engine = NeuralPipelineEngine()
    return _neural_engine

@router.post("/pipeline")
async def execute_neural_pipeline(
    req: NeuralPipelineRequest,
    request: Request,
    authorization: Optional[str] = Header(None)
):
    """Executes the 6-stage Neural Network Pipeline.
    If req.stream == True or Accept: text/event-stream, streams progressive SSE stages.
    Otherwise returns full NeuralPipelineResponse JSON.
    """
    engine = get_engine()
    accept_header = request.headers.get("accept", "")
    is_stream = req.stream or "text/event-stream" in accept_header

    if is_stream:
        return StreamingResponse(
            engine.stream_pipeline(req),
            media_type="text/event-stream",
            headers={
                "Cache-Control": "no-cache",
                "Connection": "keep-alive",
                "X-Accel-Buffering": "no"
            }
        )

    # Synchronous Execution
    result: NeuralPipelineResponse = await engine.execute(req)
    return JSONResponse(content=result.model_dump())

