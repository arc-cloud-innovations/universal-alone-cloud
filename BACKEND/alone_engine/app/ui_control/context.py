"""
ALONE Dynamic UI Control Engine - Context
Maintains active application, window, URL, and transient element memory during tasks.
"""

import time
from typing import Dict, Any, List, Optional
from pydantic import BaseModel, Field
from app.ui_control.action_primitives import UIElement, ActionResult


class UIContext(BaseModel):
    active_application: str = "Unknown"
    window_title: str = ""
    url: Optional[str] = None
    is_browser: bool = False
    timestamp: float = Field(default_factory=time.time)
    
    # Transient short-term memory of elements discovered during current task
    element_memory: Dict[str, UIElement] = Field(default_factory=dict)
    
    # Hierarchy summary for AI reasoning
    observed_elements: List[UIElement] = Field(default_factory=list)
    recent_actions: List[ActionResult] = Field(default_factory=list)

    def remember_element(self, key: str, element: UIElement) -> None:
        self.element_memory[key.lower()] = element

    def recall_element(self, key: str) -> Optional[UIElement]:
        return self.element_memory.get(key.lower())

    def clear_memory(self) -> None:
        self.element_memory.clear()
        self.observed_elements.clear()
        self.recent_actions.clear()

    def record_action_result(self, result: ActionResult) -> None:
        self.recent_actions.append(result)
        if len(self.recent_actions) > 10:
            self.recent_actions.pop(0)

    def to_summary(self) -> str:
        browser_info = f" (URL: {self.url})" if self.is_browser and self.url else ""
        elem_summary = ", ".join([f"{e.role}:{e.name or e.label}" for e in self.observed_elements[:8]])
        return f"App: '{self.active_application}', Window: '{self.window_title}'{browser_info}. Visible Elements: [{elem_summary}]"
