"""
FastAPI REST routes for Stone 5.0 Autonomous Agent.
===================================================
Section 34 Endpoints:
- POST /api/stone/agent/tasks
- GET  /api/stone/agent/tasks/{task_id}
- POST /api/stone/agent/tasks/{task_id}/continue
- POST /api/stone/agent/tasks/{task_id}/pause
- POST /api/stone/agent/tasks/{task_id}/resume
- POST /api/stone/agent/tasks/{task_id}/cancel
- POST /api/stone/agent/tasks/{task_id}/confirm
- GET  /api/stone/agent/tasks/{task_id}/events
"""

import logging
from typing import List, Dict, Any, Optional
from fastapi import APIRouter, HTTPException, Path

from backend.stone.agent.schemas import (
    CreateAgentTaskRequest, AgentTaskResponse, ConfirmTaskRequest, AgentEvent
)
from backend.stone.agent.agent import stone_agent

logger = logging.getLogger(__name__)

router = APIRouter(prefix="/api/stone/agent", tags=["stone_agent"])


@router.post("/tasks", response_model=AgentTaskResponse)
async def create_and_run_task(req: CreateAgentTaskRequest) -> AgentTaskResponse:
    """Creates and starts executing an autonomous multi-step agent task (Section 34)."""
    try:
        task = stone_agent.create_task(req)
        state = await stone_agent.execute_task(task)
        return stone_agent.to_response(state)
    except Exception as e:
        logger.error(f"Agent task creation error: {e}", exc_info=True)
        raise HTTPException(status_code=500, detail=f"Failed to execute task: {str(e)}")


@router.get("/tasks/{task_id}", response_model=AgentTaskResponse)
async def get_task(task_id: str = Path(..., description="Agent task ID")) -> AgentTaskResponse:
    """Retrieves current state and plan for a task."""
    state = stone_agent.tasks.get(task_id)
    if not state:
        raise HTTPException(status_code=404, detail="Task not found")
    return stone_agent.to_response(state)


@router.post("/tasks/{task_id}/pause", response_model=AgentTaskResponse)
async def pause_task(task_id: str = Path(..., description="Agent task ID")) -> AgentTaskResponse:
    """Pauses an executing task."""
    try:
        state = stone_agent.pause_task(task_id)
        return stone_agent.to_response(state)
    except ValueError as e:
        raise HTTPException(status_code=404, detail=str(e))


@router.post("/tasks/{task_id}/resume", response_model=AgentTaskResponse)
async def resume_task(task_id: str = Path(..., description="Agent task ID")) -> AgentTaskResponse:
    """Resumes a paused task."""
    try:
        state = await stone_agent.resume_task(task_id)
        return stone_agent.to_response(state)
    except ValueError as e:
        raise HTTPException(status_code=404, detail=str(e))


@router.post("/tasks/{task_id}/cancel", response_model=AgentTaskResponse)
async def cancel_task(task_id: str = Path(..., description="Agent task ID")) -> AgentTaskResponse:
    """Cancels a task immediately."""
    try:
        state = stone_agent.cancel_task(task_id)
        return stone_agent.to_response(state)
    except ValueError as e:
        raise HTTPException(status_code=404, detail=str(e))


@router.post("/tasks/{task_id}/confirm", response_model=AgentTaskResponse)
async def confirm_task(
    task_id: str = Path(..., description="Agent task ID"),
    req: ConfirmTaskRequest = None
) -> AgentTaskResponse:
    """Confirms or rejects an action waiting for user approval."""
    try:
        confirmed = req.confirmed if req else True
        feedback = req.user_feedback if req else None
        state = await stone_agent.confirm_task(task_id, confirmed, feedback)
        return stone_agent.to_response(state)
    except ValueError as e:
        raise HTTPException(status_code=404, detail=str(e))


@router.post("/tasks/{task_id}/continue", response_model=AgentTaskResponse)
async def continue_task(task_id: str = Path(..., description="Agent task ID")) -> AgentTaskResponse:
    """Continues execution of a task."""
    try:
        state = await stone_agent.resume_task(task_id)
        return stone_agent.to_response(state)
    except ValueError as e:
        raise HTTPException(status_code=404, detail=str(e))


@router.get("/tasks/{task_id}/events", response_model=List[AgentEvent])
async def get_task_events(task_id: str = Path(..., description="Agent task ID")) -> List[AgentEvent]:
    """Retrieves all streaming lifecycle events for a task."""
    state = stone_agent.tasks.get(task_id)
    if not state:
        raise HTTPException(status_code=404, detail="Task not found")
    return state.events
