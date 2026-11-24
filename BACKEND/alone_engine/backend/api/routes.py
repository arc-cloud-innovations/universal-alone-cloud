"""
ALONE Backend — Cloud API Endpoints
RESTful routes for command dispatch, task telemetry, device status, and health audits.
"""

from fastapi import APIRouter, HTTPException
from pydantic import BaseModel
from typing import Dict, Any, Optional, List
from app.core.brain import AloneBrain
from app.core.task_manager import TaskManager
from app.core.device_manager import DeviceManager
from app.health.health_monitor import health_monitor

router = APIRouter(prefix="/api/v1")


class CommandRequest(BaseModel):
    command: str
    device_id: Optional[str] = "macbook-01"


class CommandResponse(BaseModel):
    task_id: str
    status: str
    response: str
    plan: Optional[Dict[str, Any]] = None
    results: Optional[Dict[str, Any]] = None


@router.post("/command", response_model=CommandResponse)
async def execute_command(req: CommandRequest):
    brain = AloneBrain.get_instance()
    res = brain.process_command(req.command, device_id=req.device_id or "macbook-01")
    return CommandResponse(
        task_id=res.get("task_id", ""),
        status=res.get("status", "COMPLETED"),
        response=res.get("response", ""),
        plan=res.get("plan"),
        results=res.get("results")
    )


@router.get("/tasks")
async def list_tasks(limit: int = 20):
    tm = TaskManager.get_instance()
    return [t.model_dump() for t in tm.list_tasks(limit=limit)]


@router.get("/devices")
async def list_devices():
    dm = DeviceManager.get_instance()
    return [d.model_dump() for d in dm.list_devices()]


@router.get("/health")
async def get_health():
    return health_monitor.get_full_report()
