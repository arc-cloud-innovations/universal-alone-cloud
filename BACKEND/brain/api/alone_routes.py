"""
ALONE Master Central Request API Routes.
Exposes unified endpoints:
- POST /alone/route
- POST /alone/execute
Seamlessly unifies STONE 1.0 and CONTROL STONE 1.0.
"""

from fastapi import APIRouter
from pydantic import BaseModel
from typing import Optional, Dict, Any

from brain.router.alone_router.router import AloneMasterRouter

router = APIRouter(prefix="/alone", tags=["ALONE MASTER ROUTER"])
_master_router = AloneMasterRouter()


class AloneExecutionRequest(BaseModel):
    query: str
    context: Optional[str] = None


@router.post("/route")
def route_request(req: AloneExecutionRequest):
    category = _master_router.classify_request(req.query)
    return {
        "query": req.query,
        "category": category.value,
        "handler": "CONTROL_STONE_1_0" if category.value == "CONTROL_STONE" else ("HYBRID" if category.value == "HYBRID" else "STONE_1_0")
    }


@router.post("/execute")
async def execute_request(req: AloneExecutionRequest):
    result = await _master_router.execute_unified(req.query, context=req.context)
    return result
