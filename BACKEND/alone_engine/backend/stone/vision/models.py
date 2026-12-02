"""
Stone 4.0 - Vision Models
=========================
Core data structures for screen understanding, UI hierarchy, visual regions,
grounding targets, and vision sessions.
"""

from datetime import datetime, timezone
from typing import Optional, List, Dict, Any, Tuple
from pydantic import BaseModel, Field
import uuid


class UIElement(BaseModel):
    """Represents a discrete UI element on the Android screen."""
    id: str = Field(default_factory=lambda: f"elem_{uuid.uuid4().hex[:8]}")
    type: str = "unknown"  # button, text, image, input, checkbox, radio, switch, list, card, menu, dialog, tab, link, icon, container, unknown
    text: Optional[str] = None
    content_description: Optional[str] = None
    resource_id: Optional[str] = None
    bounds: Dict[str, int] = Field(default_factory=lambda: {"left": 0, "top": 0, "right": 0, "bottom": 0})
    clickable: bool = False
    editable: bool = False
    enabled: bool = True
    selected: bool = False
    focused: bool = False
    scrollable: bool = False
    confidence: float = 1.0

    @property
    def left(self) -> int:
        return self.bounds.get("left", 0)

    @property
    def top(self) -> int:
        return self.bounds.get("top", 0)

    @property
    def right(self) -> int:
        return self.bounds.get("right", 0)

    @property
    def bottom(self) -> int:
        return self.bounds.get("bottom", 0)

    @property
    def width(self) -> int:
        return max(0, self.right - self.left)

    @property
    def height(self) -> int:
        return max(0, self.bottom - self.top)

    @property
    def center(self) -> Tuple[int, int]:
        return (self.left + self.width // 2, self.top + self.height // 2)

    @property
    def area(self) -> int:
        return self.width * self.height

    def contains_point(self, x: int, y: int) -> bool:
        return self.left <= x <= self.right and self.top <= y <= self.bottom


class VisualRegion(BaseModel):
    """Represents a visual cluster or region detected on screen (e.g. video card, header)."""
    region_id: str = Field(default_factory=lambda: f"reg_{uuid.uuid4().hex[:8]}")
    type: str = "region"  # header, list_item, card, toolbar, navigation_bar, content_area
    bounds: Dict[str, int] = Field(default_factory=lambda: {"left": 0, "top": 0, "right": 0, "bottom": 0})
    description: Optional[str] = None
    element_ids: List[str] = Field(default_factory=list)
    confidence: float = 0.9


class ScreenContext(BaseModel):
    """Snapshot representing the parsed visual state and accessibility tree of an Android screen."""
    screen_id: str = Field(default_factory=lambda: f"scr_{uuid.uuid4().hex[:8]}")
    package_name: Optional[str] = None
    app_name: Optional[str] = None
    width: int = 1080
    height: int = 2400
    orientation: str = "portrait"  # portrait, landscape
    timestamp: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))
    elements: List[UIElement] = Field(default_factory=list)
    visible_text: List[str] = Field(default_factory=list)
    visual_regions: List[VisualRegion] = Field(default_factory=list)
    screen_state: str = "unknown"  # home, search, search_results, video_player, login, settings, dialog, chat, browser, etc.
    screen_hash: str = ""
    is_sensitive: bool = False
    redacted_fields: List[str] = Field(default_factory=list)

    def find_element_by_id(self, elem_id: str) -> Optional[UIElement]:
        for el in self.elements:
            if el.id == elem_id:
                return el
        return None


class ScreenDiff(BaseModel):
    """Semantic difference between two ScreenContext instances."""
    changed: bool = False
    summary: str = ""
    added_elements: List[UIElement] = Field(default_factory=list)
    removed_elements: List[UIElement] = Field(default_factory=list)
    state_transition: Optional[str] = None
    confidence: float = 0.95


class VisualAction(BaseModel):
    """Action to be executed on an Android screen following visual grounding."""
    action: str = "click"  # click, tap, input_text, scroll, back, select
    target_element_id: Optional[str] = None
    x: Optional[int] = None
    y: Optional[int] = None
    text: Optional[str] = None
    confidence: float = 0.0
    reason: str = ""
    screen_id: str = ""
    requires_confirmation: bool = False


class VisionSession(BaseModel):
    """Session tracking multi-turn screen understanding and UI state."""
    session_id: str = Field(default_factory=lambda: f"viss_{uuid.uuid4().hex[:12]}")
    user_id: str = "default_user"
    conversation_id: Optional[str] = None
    screen_id: Optional[str] = None
    status: str = "created"  # created, capturing, analyzing, grounding, executing, verifying, completed, failed, expired
    current_context: Optional[ScreenContext] = None
    previous_context: Optional[ScreenContext] = None
    created_at: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))
    updated_at: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))
    expires_at: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))

    @property
    def is_expired(self) -> bool:
        return datetime.now(timezone.utc) > self.expires_at
