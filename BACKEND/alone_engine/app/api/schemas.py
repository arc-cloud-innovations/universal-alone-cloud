from typing import Dict, Any, Optional, List
from pydantic import BaseModel


class HealthResponse(BaseModel):
    status: str = "healthy"
    version: str = "0.1.0"
    platform: str
    state: str
    ai_provider: Optional[str] = None
    ai_model: Optional[str] = None


class StateResponse(BaseModel):
    state: str
    session_active: bool
    session_id: Optional[str] = None


class CommandRequest(BaseModel):
    command: str
    speak_audio: Optional[bool] = False


class CommandResponse(BaseModel):
    command: str
    response: str
    state: str


class SessionStartResponse(BaseModel):
    session_id: str
    message: str = "Continuous session active."


class SessionStopResponse(BaseModel):
    status: str = "stopped"
    message: str = "Session terminated. Assistant is IDLE."
