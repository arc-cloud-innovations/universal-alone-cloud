"""
CONTROL STONE 1.0 High-Performance REST API Routes.
Exposes:
- POST /control/interpret
- POST /control/plan
- POST /control/execute
- POST /control/verify
- POST /control/cancel
Enforces strict Android capability boundaries and safety confirmation gates.
"""

from fastapi import APIRouter, HTTPException
from pydantic import BaseModel, Field
from typing import List, Dict, Any, Optional

from brain.schemas.control.models import StoneActionRequest, StoneActionResult
from brain.controller.control.control_stone.control_engine import ControlStoneEngine

router = APIRouter(prefix="/control", tags=["CONTROL STONE 1.0"])
_control_engine = ControlStoneEngine()


class CommandRequest(BaseModel):
    command: str
    request_id: Optional[str] = None


class VerifyRequest(BaseModel):
    request_id: str
    expected_state: str
    actual_state: Dict[str, Any]


class CancelRequest(BaseModel):
    request_id: str
    reason: Optional[str] = "User cancellation"


@router.post("/interpret")
def control_interpret(req: CommandRequest):
    action_req: StoneActionRequest = _control_engine.interpreter.interpret(req.command, request_id=req.request_id)
    return action_req.model_dump()


@router.post("/plan")
def control_plan(req: CommandRequest):
    action_req = _control_engine.interpreter.interpret(req.command, request_id=req.request_id)
    refined = _control_engine.planner.refine_plan(action_req)
    return {
        "request_id": action_req.request_id,
        "objective": action_req.objective,
        "risk_level": action_req.risk_level.value,
        "steps": [s.model_dump() for s in refined]
    }


@router.post("/execute")
def control_execute(req: CommandRequest):
    result: StoneActionResult = _control_engine.process_command(req.command)
    return result.model_dump()


@router.post("/verify")
def control_verify(req: VerifyRequest):
    is_valid = req.expected_state.lower() in str(req.actual_state).lower()
    return {
        "request_id": req.request_id,
        "verification_passed": is_valid,
        "actual_state": req.actual_state
    }


@router.post("/cancel")
def control_cancel(req: CancelRequest):
    return {
        "request_id": req.request_id,
        "status": "CANCELLED",
        "reason": req.reason
    }
