"""FastAPI REST and event streaming routes for Stone 2.0 Tool Intelligence (Sections 49, 50).

Endpoints:
- POST /api/stone/tasks
- GET  /api/stone/tasks/{task_id}
- POST /api/stone/tasks/{task_id}/continue
- POST /api/stone/tasks/{task_id}/cancel
- POST /api/stone/tasks/{task_id}/confirm
"""
import logging
from typing import Optional, Dict, Any, List
from fastapi import APIRouter, HTTPException, Query
from pydantic import BaseModel, Field

from backend.stone.tools.orchestrator import (
    StoneToolOrchestrator,
    TaskContext,
    TaskExecutionResponse
)
from backend.stone.tools.state import default_task_state_manager
from backend.stone.storage.repository import StoneResearchRepository

logger = logging.getLogger(__name__)

router = APIRouter(prefix="/api/stone", tags=["stone_tools"])

orchestrator = StoneToolOrchestrator()
repo = StoneResearchRepository()


class CreateTaskRequest(BaseModel):
    message: str = Field(..., description="Natural language directive or question")
    conversation_id: Optional[str] = Field("default", description="Conversation thread identifier")


class ContinueTaskRequest(BaseModel):
    message: str = Field(..., description="Follow-up directive (e.g. 'Open the first one on YouTube')")
    conversation_id: Optional[str] = Field(None, description="Optional conversation override")


class ConfirmTaskRequest(BaseModel):
    approved: bool = Field(True, description="Whether the user approved the pending action")


@router.post("/tasks", response_model=TaskExecutionResponse)
async def create_and_execute_task(req: CreateTaskRequest) -> TaskExecutionResponse:
    """Executes the full Stone 2.0 Tool Intelligence loop (Section 58)."""
    try:
        ctx = TaskContext(
            task_id="",
            conversation_id=req.conversation_id or "default"
        )
        response = await orchestrator.execute_task(request=req.message, context=ctx)

        # Persist task state to SQLite database
        task_state = default_task_state_manager.get_task(response.task_id)
        if task_state:
            repo.save_task(task_state)
            for step_id, res in task_state.tool_results.items():
                repo.save_tool_result(response.task_id, step_id, res)
            for step_id, ver in task_state.verification_results.items():
                repo.save_verification(response.task_id, step_id, ver)

        return response
    except Exception as e:
        logger.error(f"Task creation failed for '{req.message}': {e}", exc_info=True)
        raise HTTPException(status_code=500, detail=f"Task execution failed: {str(e)}")


@router.get("/tasks/{task_id}")
async def get_task_status(task_id: str) -> Dict[str, Any]:
    """Retrieves current execution state of a Stone 2.0 task."""
    state = default_task_state_manager.get_task(task_id)
    if state:
        return state.model_dump()

    # Fallback to database
    db_task = repo.get_task(task_id)
    if db_task:
        return db_task

    raise HTTPException(status_code=404, detail=f"Task '{task_id}' not found")


@router.post("/tasks/{task_id}/continue", response_model=TaskExecutionResponse)
async def continue_task_turn(
    task_id: str,
    req: ContinueTaskRequest
) -> TaskExecutionResponse:
    """Continues a multi-turn conversation referencing prior task results (Section 31)."""
    parent_state = default_task_state_manager.get_task(task_id)
    conv_id = req.conversation_id or (parent_state.conversation_id if parent_state else "default")

    ctx = TaskContext(
        task_id=f"cont_{task_id}",
        conversation_id=conv_id
    )

    # Prime context memory from parent task results
    if parent_state and parent_state.tool_results:
        for s_id, t_res in parent_state.tool_results.items():
            ctx.memory.set_step_result(s_id, t_res.result)

    response = await orchestrator.execute_task(request=req.message, context=ctx)
    return response


@router.post("/tasks/{task_id}/cancel")
async def cancel_task(task_id: str) -> Dict[str, Any]:
    """Cancels an active task execution (Section 30)."""
    cancelled = default_task_state_manager.cancel_task(task_id)
    if not cancelled:
        raise HTTPException(status_code=404, detail=f"Task '{task_id}' not found or already terminated")

    repo.update_task_status(task_id, "cancelled")
    return {"task_id": task_id, "status": "cancelled"}


@router.post("/tasks/{task_id}/confirm", response_model=TaskExecutionResponse)
async def confirm_task(
    task_id: str,
    req: ConfirmTaskRequest
) -> TaskExecutionResponse:
    """Approves or rejects a task paused in waiting_confirmation status (Section 29)."""
    task = default_task_state_manager.get_task(task_id)
    if not task:
        raise HTTPException(status_code=404, detail=f"Task '{task_id}' not found")

    if not req.approved:
        task.cancel()
        repo.update_task_status(task_id, "cancelled", final_answer="Action was rejected by user.")
        return TaskExecutionResponse(
            task_id=task_id,
            status="cancelled",
            answer="Action was rejected by user."
        )

    # Resume task execution with is_confirmed=True
    ctx = TaskContext(
        task_id=task_id,
        conversation_id=task.conversation_id,
        is_confirmed=True
    )
    # Prime memory
    for s_id, t_res in task.tool_results.items():
        ctx.memory.set_step_result(s_id, t_res.result)

    response = await orchestrator.execute_task(
        request=task.goal,
        context=ctx,
        task_id=task_id
    )
    return response
