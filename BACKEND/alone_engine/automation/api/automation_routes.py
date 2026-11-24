"""
ALONE — Automation API Endpoints.
FastAPI router exposing task creation, status polling, approvals, and SSE event streaming.
"""

import asyncio
import json
from typing import Any, Dict, List, Optional
from fastapi import APIRouter, Header, HTTPException, Request
from fastapi.responses import JSONResponse, StreamingResponse
from pydantic import BaseModel
from automation.orchestrator.task_manager import AutomationTaskManager
from automation.schemas.automation_models import AutomationTask

router = APIRouter(prefix="/v1/automation", tags=["ALONE Automation Agent"])
task_manager = AutomationTaskManager.get_instance()


class CreateTaskRequest(BaseModel):
    goal: str
    project_id: Optional[str] = "alone-core"
    project_path: Optional[str] = None
    branch_name: Optional[str] = None
    user_id: Optional[str] = None


class ApprovalActionRequest(BaseModel):
    approved: bool
    user: Optional[str] = None


@router.post("/tasks")
async def create_automation_task(req: CreateTaskRequest, request: Request):
    """Creates and starts an independent Antigravity development task."""
    if not req.goal or not req.goal.strip():
        raise HTTPException(status_code=400, detail="Task goal is required")

    task = task_manager.create_task(
        goal=req.goal.strip(),
        project_id=req.project_id or "alone-core",
        project_path=req.project_path,
        user_id=req.user_id,
        branch_name=req.branch_name,
    )

    # Launch task execution asynchronously in background
    asyncio.create_task(task_manager.execute_task(task.task_id))

    return JSONResponse(
        status_code=201,
        content={"success": True, "task": task.dict()},
    )


@router.get("/tasks")
async def list_automation_tasks(user_id: Optional[str] = None):
    """Lists automation tasks."""
    tasks = task_manager.list_tasks(user_id)
    return {"success": True, "tasks": [t.dict() for t in tasks]}


@router.get("/tasks/{task_id}")
async def get_automation_task(task_id: str):
    """Retrieves a single task and its current status, events, and verification."""
    task = task_manager.get_task(task_id)
    if not task:
        raise HTTPException(status_code=404, detail=f"Task {task_id} not found")
    return {"success": True, "task": task.dict()}


@router.post("/tasks/{task_id}/approval")
async def resolve_task_approval(task_id: str, req: ApprovalActionRequest):
    """Resolves a pending human approval for risky operations or git commits."""
    task = task_manager.get_task(task_id)
    if not task:
        raise HTTPException(status_code=404, detail=f"Task {task_id} not found")

    updated_task = task_manager.approve_task(task_id, approved=req.approved, user=req.user)
    if req.approved:
        asyncio.create_task(task_manager.execute_task(task_id))

    return {"success": True, "task": updated_task.dict()}


@router.get("/tasks/{task_id}/stream")
async def stream_task_events(task_id: str):
    """Streams live execution events over Server-Sent Events (SSE)."""
    task = task_manager.get_task(task_id)
    if not task:
        raise HTTPException(status_code=404, detail=f"Task {task_id} not found")

    async def event_generator():
        sent_event_ids = set()
        while True:
            t = task_manager.get_task(task_id)
            if not t:
                break
            for ev in t.events:
                if ev.event_id not in sent_event_ids:
                    sent_event_ids.add(ev.event_id)
                    yield f"event: task_event\ndata: {json.dumps(ev.dict())}\n\n"

            if t.status in (
                t.status.SUCCEEDED,
                t.status.FAILED,
                t.status.CANCELLED,
                t.status.WAITING_FOR_APPROVAL,
            ):
                yield f"event: task_status\ndata: {json.dumps({'status': t.status.value, 'task': t.dict()})}\n\n"
                if t.status != t.status.WAITING_FOR_APPROVAL:
                    break

            await asyncio.sleep(0.5)

    return StreamingResponse(
        event_generator(),
        media_type="text/event-stream",
        headers={"Cache-Control": "no-cache", "Connection": "keep-alive"},
    )
