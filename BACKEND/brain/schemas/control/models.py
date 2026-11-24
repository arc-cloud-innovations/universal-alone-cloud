"""
CONTROL STONE 1.0 Data Schemas.
Defines Android control requests, actions, observations, capability levels, risk levels, and recovery actions.
Strictly Android execution only. No conversational reasoning.
"""

from enum import Enum
from typing import List, Dict, Any, Optional
from pydantic import BaseModel, Field
import time


class RiskLevel(str, Enum):
    LOW_RISK = "LOW_RISK"
    MEDIUM_RISK = "MEDIUM_RISK"
    HIGH_RISK = "HIGH_RISK"


class CapabilityStatus(str, Enum):
    SUPPORTED = "SUPPORTED"
    UNSUPPORTED = "UNSUPPORTED"
    REQUIRES_PERMISSION = "REQUIRES_PERMISSION"
    REQUIRES_USER_ACTION = "REQUIRES_USER_ACTION"
    DEVICE_DEPENDENT = "DEVICE_DEPENDENT"


class RecoveryStrategy(str, Enum):
    RETRY = "RETRY"
    REPLAN = "REPLAN"
    REQUEST_PERMISSION = "REQUEST_PERMISSION"
    ASK_USER = "ASK_USER"
    ABORT = "ABORT"


class ActionType(str, Enum):
    LAUNCH_APP = "launch_app"
    SWITCH_APP = "switch_app"
    TAP = "tap"
    TYPE_TEXT = "type_text"
    SUBMIT = "submit"
    SCROLL = "scroll"
    SWIPE = "swipe"
    BACK = "back"
    HOME = "home"
    FIND_ELEMENT = "find_element"
    OBSERVE_SCREEN = "observe_screen"
    APP_FUNCTION_CALL = "app_function_call"
    CHANGE_SETTING = "change_setting"
    SEND_NOTIFICATION = "send_notification"
    READ_DEVICE_INFO = "read_device_info"
    FILE_OPERATION = "file_operation"


class AndroidActionStep(BaseModel):
    action: ActionType
    target: Optional[str] = None
    parameters: Dict[str, Any] = Field(default_factory=dict)
    risk_level: RiskLevel = RiskLevel.LOW_RISK
    expected_state: Optional[str] = None


class StoneActionRequest(BaseModel):
    request_id: str
    source: str = "STONE_1_0"
    objective: str
    target_app: Optional[str] = None
    actions: List[AndroidActionStep] = Field(default_factory=list)
    risk_level: RiskLevel = RiskLevel.LOW_RISK
    required_permissions: List[str] = Field(default_factory=list)
    confirmation_required: bool = False
    expected_result: Optional[str] = None
    timeout: float = 30.0


class StoneActionResult(BaseModel):
    request_id: str
    status: str  # SUCCESS, PARTIAL_SUCCESS, FAILED, REQUIRES_CONFIRMATION, CANCELLED
    completed_actions: List[str] = Field(default_factory=list)
    failed_action: Optional[str] = None
    observed_state: Dict[str, Any] = Field(default_factory=dict)
    error: Optional[str] = None
    verification: bool = False
    timestamp: float = Field(default_factory=time.time)


class ScreenElement(BaseModel):
    role: str
    label: Optional[str] = None
    clickable: bool = False
    editable: bool = False
    selected: bool = False
    bounds: Optional[List[int]] = None  # [left, top, right, bottom]
    element_id: Optional[str] = None


class ScreenObservation(BaseModel):
    package_name: str
    activity_name: Optional[str] = None
    screen_type: str = "general"
    elements: List[ScreenElement] = Field(default_factory=list)
    keyboard_visible: bool = False
    loading: bool = False
    dialog_visible: bool = False
    permission_prompt_visible: bool = False
    timestamp: float = Field(default_factory=time.time)
