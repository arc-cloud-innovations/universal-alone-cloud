"""Stone 3.0 Personal Memory & User Understanding - API & DTO Schemas.

Defines Pydantic request and response schemas for memory endpoints.
"""

from __future__ import annotations
from datetime import datetime
from typing import Any, Dict, List, Optional
from pydantic import BaseModel, Field
from .models import Memory, UserProfileContext


class MemoryCreateRequest(BaseModel):
    user_id: str = "default_user"
    content: str
    type: str = "semantic"
    category: str = "general"
    importance: float = 0.5
    confidence: float = 1.0
    source: str = "explicit_user"
    structured_data: Dict[str, Any] = Field(default_factory=dict)
    project_id: Optional[str] = None
    conversation_id: Optional[str] = None
    task_id: Optional[str] = None
    research_id: Optional[str] = None
    ttl_seconds: Optional[int] = None


class MemoryUpdateRequest(BaseModel):
    content: Optional[str] = None
    category: Optional[str] = None
    importance: Optional[float] = None
    confidence: Optional[float] = None
    structured_data: Optional[Dict[str, Any]] = None
    status: Optional[str] = None
    change_source: Optional[str] = "api_patch"


class MemorySearchFilters(BaseModel):
    type: Optional[str] = None
    category: Optional[str] = None
    project_id: Optional[str] = None
    task_id: Optional[str] = None
    research_id: Optional[str] = None
    status: Optional[str] = "active"
    min_importance: Optional[float] = None


class MemorySearchRequest(BaseModel):
    user_id: str = "default_user"
    query: str
    limit: int = 10
    filters: Optional[MemorySearchFilters] = None


class MemoryListResponse(BaseModel):
    memories: List[Memory]
    total: int


class RememberRequest(BaseModel):
    user_id: str = "default_user"
    statement: str
    project_id: Optional[str] = None
    conversation_id: Optional[str] = None


class ForgetRequest(BaseModel):
    user_id: str = "default_user"
    target: str
    scope: Optional[str] = "all"  # 'project', 'company', 'preference', 'all'
    project_id: Optional[str] = None


class ForgetResponse(BaseModel):
    deleted_count: int
    message: str
    deleted_memory_ids: List[str]


class MemoryContextBlock(BaseModel):
    user_context: List[str] = Field(default_factory=list)
    relevant_memories: List[Memory] = Field(default_factory=list)
    active_conversation: Dict[str, Any] = Field(default_factory=dict)
    active_project: Dict[str, Any] = Field(default_factory=dict)
    active_task: Dict[str, Any] = Field(default_factory=dict)
    research_context: List[Dict[str, Any]] = Field(default_factory=list)
    user_profile: Optional[UserProfileContext] = None
