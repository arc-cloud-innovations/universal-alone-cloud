"""FastAPI REST routes for Stone 3.0 Personal Memory & User Understanding.

Section 41 Endpoints:
- POST   /api/stone/memory
- GET    /api/stone/memory
- GET    /api/stone/memory/{id}
- PATCH  /api/stone/memory/{id}
- DELETE /api/stone/memory/{id}
- POST   /api/stone/memory/search
- POST   /api/stone/memory/remember
- POST   /api/stone/memory/forget
- GET    /api/stone/conversations/{conversation_id}/memory
- GET    /api/stone/projects/{project_id}/memory
"""

import logging
from typing import Optional, List, Dict, Any
from fastapi import APIRouter, HTTPException, Query, Path
from pydantic import BaseModel, Field

from backend.stone.memory.models import Memory
from backend.stone.memory.schemas import (
    MemoryCreateRequest,
    MemoryUpdateRequest,
    MemorySearchFilters,
    MemorySearchRequest,
    MemoryListResponse,
    RememberRequest,
    ForgetRequest,
    ForgetResponse,
)
from backend.stone.memory.service import MemoryService
from backend.stone.memory.permissions import MemoryPermissionError

logger = logging.getLogger(__name__)

router = APIRouter(prefix="/api/stone", tags=["stone_memory"])
memory_service = MemoryService()


@router.post("/memory", response_model=Memory)
async def create_memory(req: MemoryCreateRequest) -> Memory:
    """Create a new memory (Section 41)."""
    try:
        mem = await memory_service.remember(
            user_id=req.user_id,
            content=req.content,
            memory_type=req.type,
            category=req.category,
            importance=req.importance,
            confidence=req.confidence,
            source=req.source,
            project_id=req.project_id,
            conversation_id=req.conversation_id,
            task_id=req.task_id,
            research_id=req.research_id,
            structured_data=req.structured_data,
        )
        return mem
    except ValueError as e:
        raise HTTPException(status_code=400, detail=str(e))
    except Exception as e:
        logger.error(f"Error creating memory: {e}")
        raise HTTPException(status_code=500, detail="Internal memory creation error")


@router.get("/memory", response_model=MemoryListResponse)
def list_memories(
    user_id: str = Query("default_user", description="Requesting user ID"),
    type: Optional[str] = Query(None, description="Filter by memory type"),
    category: Optional[str] = Query(None, description="Filter by category"),
    project_id: Optional[str] = Query(None, description="Filter by project ID"),
    min_importance: Optional[float] = Query(None, description="Minimum importance"),
    status: Optional[str] = Query("active", description="Status filter"),
    limit: int = Query(50, ge=1, le=200),
    offset: int = Query(0, ge=0),
) -> MemoryListResponse:
    """Inspect and list memories with filters (Section 23 & 41)."""
    filters = MemorySearchFilters(
        type=type,
        category=category,
        project_id=project_id,
        min_importance=min_importance,
        status=status,
    )
    memories = memory_service.search(
        user_id=user_id,
        filters=filters,
        limit=limit,
        offset=offset,
    )
    return MemoryListResponse(memories=memories, total=len(memories))


@router.get("/memory/{memory_id}", response_model=Memory)
def get_memory(
    memory_id: str = Path(..., description="Memory ID"),
    user_id: str = Query("default_user", description="Requesting user ID"),
) -> Memory:
    """Get single memory by ID with multi-user isolation check."""
    try:
        mem = memory_service.get_memory(memory_id=memory_id, user_id=user_id)
        if not mem:
            raise HTTPException(status_code=404, detail="Memory not found")
        return mem
    except MemoryPermissionError as e:
        raise HTTPException(status_code=403, detail=str(e))


@router.patch("/memory/{memory_id}", response_model=Memory)
def update_memory(
    memory_id: str = Path(..., description="Memory ID to update"),
    req: MemoryUpdateRequest = ...,
    user_id: str = Query("default_user", description="Requesting user ID"),
) -> Memory:
    """Update memory content, category, importance, or status (Section 24)."""
    try:
        updated = memory_service.update(memory_id=memory_id, user_id=user_id, req=req)
        if not updated:
            raise HTTPException(status_code=404, detail="Memory not found")
        return updated
    except MemoryPermissionError as e:
        raise HTTPException(status_code=403, detail=str(e))
    except ValueError as e:
        raise HTTPException(status_code=400, detail=str(e))


@router.delete("/memory/{memory_id}")
def delete_memory(
    memory_id: str = Path(..., description="Memory ID to delete"),
    user_id: str = Query("default_user", description="Requesting user ID"),
) -> Dict[str, Any]:
    """Delete a memory by ID (Section 25)."""
    try:
        success = memory_service.delete_by_id(memory_id=memory_id, user_id=user_id)
        if not success:
            raise HTTPException(status_code=404, detail="Memory not found or unauthorized")
        return {"status": "deleted", "memory_id": memory_id}
    except MemoryPermissionError as e:
        raise HTTPException(status_code=403, detail=str(e))


@router.post("/memory/search", response_model=MemoryListResponse)
async def search_memories(req: MemorySearchRequest) -> MemoryListResponse:
    """Hybrid vector + keyword search over memories (Section 42)."""
    results = await memory_service.retrieve(
        user_id=req.user_id,
        query=req.query,
        limit=req.limit,
        filters=req.filters,
        project_id=req.filters.project_id if req.filters else None,
    )
    return MemoryListResponse(memories=results, total=len(results))


@router.post("/memory/remember", response_model=Memory)
async def natural_remember(req: RememberRequest) -> Memory:
    """Explicitly remember a statement (Section 9)."""
    try:
        mem = await memory_service.remember(
            user_id=req.user_id,
            content=req.statement,
            source="explicit_user",
            project_id=req.project_id,
            conversation_id=req.conversation_id,
        )
        return mem
    except ValueError as e:
        raise HTTPException(status_code=400, detail=str(e))


@router.post("/memory/forget", response_model=ForgetResponse)
def natural_forget(req: ForgetRequest) -> ForgetResponse:
    """Natural language scoped forgetting (Section 9 & 25)."""
    count, deleted_ids, msg = memory_service.forget(
        user_id=req.user_id,
        target=req.target,
        project_id=req.project_id,
    )
    return ForgetResponse(
        deleted_count=count,
        deleted_memory_ids=deleted_ids,
        message=msg,
    )


@router.get("/conversations/{conversation_id}/memory")
def get_conversation_memory(
    conversation_id: str = Path(..., description="Conversation ID"),
    user_id: str = Query("default_user"),
) -> Dict[str, Any]:
    """Retrieve message history and compressed summary for conversation."""
    msgs = memory_service.repository.get_recent_messages(conversation_id, limit=50)
    summary = memory_service.repository.get_summary(conversation_id)
    return {
        "conversation_id": conversation_id,
        "message_count": len(msgs),
        "messages": [m.dict() for m in msgs],
        "summary": summary.dict() if summary else None,
    }


@router.get("/projects/{project_id}/memory", response_model=MemoryListResponse)
def get_project_memory(
    project_id: str = Path(..., description="Project ID"),
    user_id: str = Query("default_user"),
) -> MemoryListResponse:
    """Retrieve all memories scoped to a project."""
    filters = MemorySearchFilters(project_id=project_id, status="active")
    memories = memory_service.search(user_id=user_id, filters=filters, limit=100)
    return MemoryListResponse(memories=memories, total=len(memories))
