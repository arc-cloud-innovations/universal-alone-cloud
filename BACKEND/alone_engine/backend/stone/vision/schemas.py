"""
Stone 4.0 - Vision API Schemas
==============================
Pydantic schemas for vision endpoints: screen analysis, element grounding,
screen diffing, and session context.
"""

from typing import Optional, List, Dict, Any, Tuple
from pydantic import BaseModel, Field
from backend.stone.vision.models import UIElement, ScreenContext, VisualAction


class RawUIHierarchyNode(BaseModel):
    """Raw node directly received from Android Accessibility Service."""
    text: Optional[str] = None
    contentDescription: Optional[str] = None
    className: Optional[str] = None
    resourceId: Optional[str] = None
    bounds: Optional[Dict[str, int]] = None
    clickable: bool = False
    editable: bool = False
    enabled: bool = True
    selected: bool = False
    focused: bool = False
    scrollable: bool = False
    isPassword: bool = False
    children: Optional[List["RawUIHierarchyNode"]] = None


class ScreenCaptureInput(BaseModel):
    """Payload representing a captured screen from the Android client."""
    screenshot_base64: Optional[str] = None
    ui_hierarchy: Optional[List[Dict[str, Any]]] = None
    package_name: Optional[str] = None
    app_name: Optional[str] = None
    width: int = 1080
    height: int = 2400
    orientation: str = "portrait"
    timestamp_ms: Optional[int] = None


class AnalyzeScreenRequest(BaseModel):
    """Request to analyze screen or answer a question regarding the current screen."""
    session_id: Optional[str] = None
    user_id: str = "default_user"
    question: Optional[str] = "What is on my screen?"
    screen_context: Optional[ScreenContext] = None
    screenshot_base64: Optional[str] = None
    ui_hierarchy: Optional[List[Dict[str, Any]]] = None
    package_name: Optional[str] = None
    app_name: Optional[str] = None
    width: int = 1080
    height: int = 2400
    orientation: str = "portrait"


class AnalyzeScreenResponse(BaseModel):
    """Response containing screen analysis and Q&A answer."""
    session_id: str
    screen_id: str
    answer: str
    screen_state: str
    confidence: float
    elements: List[UIElement] = Field(default_factory=list)
    visible_text: List[str] = Field(default_factory=list)
    app_name: Optional[str] = None
    package_name: Optional[str] = None
    is_sensitive: bool = False
    redacted_fields: List[str] = Field(default_factory=list)


class CandidateElement(BaseModel):
    """Potential grounded candidate element with confidence ranking."""
    element: UIElement
    score: float
    reason: str


class GroundElementRequest(BaseModel):
    """Request to ground a natural language reference into a concrete UIElement."""
    session_id: Optional[str] = None
    user_id: str = "default_user"
    query: str
    screen_context: Optional[ScreenContext] = None
    action_type: str = "click"


class GroundElementResponse(BaseModel):
    """Result of visual grounding."""
    session_id: str
    query: str
    selected_element: Optional[UIElement] = None
    target_coordinates: Optional[Tuple[int, int]] = None
    action: Optional[VisualAction] = None
    confidence: float = 0.0
    candidates: List[CandidateElement] = Field(default_factory=list)
    clarification_needed: bool = False
    clarification_prompt: Optional[str] = None


class CompareScreenRequest(BaseModel):
    """Request to compare two screen snapshots to detect changes."""
    session_id: Optional[str] = None
    user_id: str = "default_user"
    previous_context: Optional[ScreenContext] = None
    current_context: Optional[ScreenContext] = None


class CompareScreenResponse(BaseModel):
    """Result of screen comparison."""
    session_id: str
    changed: bool
    summary: str
    state_transition: Optional[str] = None
    added_element_count: int = 0
    removed_element_count: int = 0
    confidence: float = 0.95
