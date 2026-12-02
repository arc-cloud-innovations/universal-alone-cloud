from typing import Optional, Dict, Any
from pydantic import BaseModel, Field


class SessionRecord(BaseModel):
    session_id: str
    created_at: float
    last_activity: float
    turn_count: int = 0
    status: str = "active"


class MessageRecord(BaseModel):
    id: Optional[int] = None
    session_id: str
    timestamp: float
    role: str
    content: str
    tool_used: Optional[str] = None


class CommandRecord(BaseModel):
    id: Optional[int] = None
    session_id: str
    timestamp: float
    raw_command: str
    intent: Optional[str] = None
    planned_tool: Optional[str] = None


class ActionRecord(BaseModel):
    id: Optional[int] = None
    session_id: str
    timestamp: float
    tool_name: str
    parameters: str
    result: str
    status: str


class VerificationRecord(BaseModel):
    id: Optional[int] = None
    action_id: Optional[int] = None
    timestamp: float
    tool_name: str
    passed: bool
    message: str


class MemoryRecord(BaseModel):
    id: Optional[int] = None
    key: str
    value: str
    category: str = "preference"
    created_at: float
    updated_at: float
