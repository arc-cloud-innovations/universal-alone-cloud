"""
ALONE AI Schemas
================
Strict data models and schemas for Mistral LLM planning, intent, tool calling, and action execution.
"""

from enum import Enum
from typing import List, Dict, Any, Optional
from pydantic import BaseModel, Field


class IntentType(str, Enum):
    OPEN_APPLICATION = "OPEN_APPLICATION"
    SEARCH_WEB = "SEARCH_WEB"
    FILE_SEARCH = "FILE_SEARCH"
    SYSTEM_STATUS = "SYSTEM_STATUS"
    MEDIA_CONTROL = "MEDIA_CONTROL"
    SYSTEM_CONTROL = "SYSTEM_CONTROL"
    UI_INTERACTION = "UI_INTERACTION"
    CODE_ANALYSIS = "CODE_ANALYSIS"
    CODE_MODIFICATION = "CODE_MODIFICATION"
    GITHUB_OPERATION = "GITHUB_OPERATION"
    GITHUB_CLOUD_AUTOMATION = "GITHUB_CLOUD_AUTOMATION"
    COMMUNICATION = "COMMUNICATION"
    INFORMATION_REQUEST = "INFORMATION_REQUEST"
    MULTI_STEP_TASK = "MULTI_STEP_TASK"
    UNKNOWN = "UNKNOWN"


class ActionType(str, Enum):
    # UI Observation & Interaction Primitives
    OBSERVE = "OBSERVE"
    READ = "READ"
    FIND = "FIND"
    CLICK = "CLICK"
    DOUBLE_CLICK = "DOUBLE_CLICK"
    RIGHT_CLICK = "RIGHT_CLICK"
    FOCUS = "FOCUS"
    TYPE = "TYPE"
    KEYPRESS = "KEYPRESS"
    SCROLL = "SCROLL"
    SELECT = "SELECT"
    HOVER = "HOVER"
    DRAG = "DRAG"
    DROP = "DROP"
    WAIT = "WAIT"

    # Application Navigation
    OPEN = "OPEN"
    CLOSE = "CLOSE"
    BACK = "BACK"
    FORWARD = "FORWARD"
    REFRESH = "REFRESH"

    # Application Lifecycle
    OPEN_APPLICATION = "OPEN_APPLICATION"
    CLOSE_APPLICATION = "CLOSE_APPLICATION"
    SWITCH_APPLICATION = "SWITCH_APPLICATION"
    OPEN_URL = "OPEN_URL"

    # Clipboard & File Ops
    COPY = "COPY"
    PASTE = "PASTE"
    SAVE = "SAVE"
    CREATE_FILE = "CREATE_FILE"
    READ_FILE = "READ_FILE"
    WRITE_FILE = "WRITE_FILE"
    DELETE_FILE = "DELETE_FILE"
    MOVE_FILE = "MOVE_FILE"
    COPY_FILE = "COPY_FILE"
    RENAME_FILE = "RENAME_FILE"
    CREATE_FOLDER = "CREATE_FOLDER"
    SEARCH_FILES = "SEARCH_FILES"
    OPEN_FILE = "OPEN_FILE"

    # System & Media Control
    SET_VOLUME = "SET_VOLUME"
    MUTE = "MUTE"
    UNMUTE = "UNMUTE"
    PLAY_MEDIA = "PLAY_MEDIA"
    PAUSE_MEDIA = "PAUSE_MEDIA"
    NEXT_MEDIA = "NEXT_MEDIA"
    PREVIOUS_MEDIA = "PREVIOUS_MEDIA"
    SET_BRIGHTNESS = "SET_BRIGHTNESS"
    LOCK_DEVICE = "LOCK_DEVICE"
    SLEEP_DEVICE = "SLEEP_DEVICE"
    TAKE_SCREENSHOT = "TAKE_SCREENSHOT"

    # System Info
    GET_BATTERY = "GET_BATTERY"
    GET_NETWORK_STATUS = "GET_NETWORK_STATUS"
    GET_SYSTEM_INFO = "GET_SYSTEM_INFO"
    GET_PROCESS_INFO = "GET_PROCESS_INFO"

    # Verification & Meta
    VERIFY = "VERIFY"
    ASK_USER = "ASK_USER"
    COMPLETE = "COMPLETE"
    FAIL = "FAIL"
    ROLLBACK = "ROLLBACK"


class RiskLevel(str, Enum):
    LOW = "low"
    MEDIUM = "medium"
    HIGH = "high"
    CRITICAL = "critical"


class PrimitiveAction(BaseModel):
    type: ActionType
    target: Optional[str] = None
    text: Optional[str] = None
    key: Optional[str] = None
    direction: Optional[str] = None
    amount: Optional[int] = None
    value: Optional[Any] = None
    condition: Optional[str] = None
    timeout: Optional[float] = 5.0
    arguments: Dict[str, Any] = Field(default_factory=dict)
    parameters: Dict[str, Any] = Field(default_factory=dict)


class ToolCall(BaseModel):
    tool: str
    arguments: Dict[str, Any] = Field(default_factory=dict)
    risk_level: RiskLevel = RiskLevel.LOW
    requires_confirmation: bool = False


class TaskPlan(BaseModel):
    task_id: str
    intent: IntentType
    device_id: str = "local"
    risk_level: RiskLevel = RiskLevel.LOW
    requires_confirmation: bool = False
    description: str = ""
    actions: List[PrimitiveAction] = Field(default_factory=list)
    clarification_question: Optional[str] = None


class IntentResult(BaseModel):
    intent: IntentType
    confidence: float
    target_app: Optional[str] = None
    parameters: Dict[str, Any] = Field(default_factory=dict)
    entities: Dict[str, Any] = Field(default_factory=dict)
    raw_query: Optional[str] = None
    is_ambiguous: bool = False
    clarification: Optional[str] = None


class ExecutionResult(BaseModel):
    success: bool
    action: Optional[PrimitiveAction] = None
    action_type: Optional[str] = None
    message: str = ""
    data: Dict[str, Any] = Field(default_factory=dict)
    needs_recovery: bool = False
    error: Optional[str] = None
