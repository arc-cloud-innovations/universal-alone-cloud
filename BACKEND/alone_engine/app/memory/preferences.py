"""
ALONE — User Preferences
Persistent configuration for user experience, confirmation sensitivities, and voice traits.
"""

from typing import Dict, Any
from pydantic import BaseModel, Field


class UserPreferences(BaseModel):
    user_name: str = "Revenge"
    confirmation_level: str = "standard"  # "strict", "standard", "permissive"
    voice_speed: float = 1.0
    speak_responses: bool = True
    dark_mode: bool = True
    floating_ui_auto_dismiss_seconds: float = 4.0
    custom_rules: Dict[str, Any] = Field(default_factory=dict)


class PreferencesManager:
    """Stores and modifies persistent user customization."""

    def __init__(self):
        self._prefs = UserPreferences()

    def get_preferences(self) -> UserPreferences:
        return self._prefs

    def update(self, **kwargs):
        for k, v in kwargs.items():
            if hasattr(self._prefs, k):
                setattr(self._prefs, k, v)
