"""Stone 3.0 Personal Memory & User Understanding - Domain Models.

Defines core memory entities, enumerations, and data structures.
"""

from __future__ import annotations
from datetime import datetime, timezone
from enum import Enum
from typing import Any, Dict, List, Optional
from pydantic import BaseModel, Field


class MemoryType(str, Enum):
    SEMANTIC = "semantic"
    EPISODIC = "episodic"
    PREFERENCE = "preference"
    PROJECT = "project"
    TASK = "task"
    RESEARCH = "research"
    RELATIONSHIP = "relationship"
    CONVERSATION_SUMMARY = "conversation_summary"


class MemoryCategory(str, Enum):
    IDENTITY = "identity"
    PREFERENCE = "preference"
    COMMUNICATION = "communication"
    COMPANY = "company"
    PROJECT = "project"
    TECHNOLOGY = "technology"
    WORKFLOW = "workflow"
    TASK = "task"
    RESEARCH = "research"
    RELATIONSHIP = "relationship"
    GOAL = "goal"
    GENERAL = "general"
    TEMPORARY = "temporary"


class MemorySource(str, Enum):
    EXPLICIT_USER = "explicit_user"
    CONVERSATION = "conversation"
    TASK = "task"
    RESEARCH = "research"
    TOOL = "tool"
    SYSTEM = "system"
    IMPORT = "import"


class MemoryStatus(str, Enum):
    ACTIVE = "active"
    SUPERSEDED = "superseded"
    EXPIRED = "expired"
    DELETED = "deleted"


class Memory(BaseModel):
    id: str
    user_id: str
    type: str = MemoryType.SEMANTIC.value
    category: str = MemoryCategory.GENERAL.value
    content: str
    structured_data: Dict[str, Any] = Field(default_factory=dict)
    importance: float = 0.5
    confidence: float = 1.0
    source: str = MemorySource.CONVERSATION.value
    created_at: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))
    updated_at: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))
    last_accessed_at: Optional[datetime] = None
    expires_at: Optional[datetime] = None
    version: int = 1
    status: str = MemoryStatus.ACTIVE.value
    project_id: Optional[str] = None
    conversation_id: Optional[str] = None
    task_id: Optional[str] = None
    research_id: Optional[str] = None


class MemoryVersion(BaseModel):
    id: Optional[int] = None
    memory_id: str
    version: int
    content: str
    structured_data: Dict[str, Any] = Field(default_factory=dict)
    change_source: Optional[str] = None
    changed_at: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))


class CandidateMemory(BaseModel):
    content: str
    type: str = MemoryType.SEMANTIC.value
    category: str = MemoryCategory.GENERAL.value
    importance: float = 0.5
    confidence: float = 0.8
    source: str = MemorySource.CONVERSATION.value
    structured_data: Dict[str, Any] = Field(default_factory=dict)
    project_id: Optional[str] = None
    conversation_id: Optional[str] = None
    task_id: Optional[str] = None
    research_id: Optional[str] = None
    expires_at: Optional[datetime] = None


class ConversationMessage(BaseModel):
    message_id: str
    conversation_id: str
    user_id: str
    role: str
    content: str
    metadata: Dict[str, Any] = Field(default_factory=dict)
    timestamp: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))


class ConversationSummary(BaseModel):
    conversation_id: str
    user_id: str
    summary: str
    decisions: List[str] = Field(default_factory=list)
    open_tasks: List[str] = Field(default_factory=list)
    entities: List[str] = Field(default_factory=list)
    updated_at: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))


class UserProfileContext(BaseModel):
    user_id: str
    communication_preferences: List[str] = Field(default_factory=list)
    active_projects: List[Dict[str, Any]] = Field(default_factory=list)
    long_term_goals: List[str] = Field(default_factory=list)
    technology_preferences: List[str] = Field(default_factory=list)
    workflow_preferences: List[str] = Field(default_factory=list)
    language_preferences: List[str] = Field(default_factory=list)
    relevant_recurring_context: List[str] = Field(default_factory=list)
