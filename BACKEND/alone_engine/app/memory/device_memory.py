"""
ALONE — Device Memory
Stores historical device contexts, habitual usage patterns, and platform settings.
"""

from typing import Dict, Any, Optional
from pydantic import BaseModel, Field


class DeviceProfile(BaseModel):
    device_id: str
    preferred_browser: str = "Google Chrome"
    preferred_editor: str = "Visual Studio Code"
    preferred_music_player: str = "Spotify"
    last_known_active_app: Optional[str] = None
    custom_settings: Dict[str, Any] = Field(default_factory=dict)


class DeviceMemory:
    """Manages remembered device states and configurations."""

    def __init__(self):
        self._profiles: Dict[str, DeviceProfile] = {
            "macbook-01": DeviceProfile(device_id="macbook-01")
        }

    def get_profile(self, device_id: str = "macbook-01") -> DeviceProfile:
        if device_id not in self._profiles:
            self._profiles[device_id] = DeviceProfile(device_id=device_id)
        return self._profiles[device_id]

    def update_preferred_app(self, category: str, app_name: str, device_id: str = "macbook-01"):
        prof = self.get_profile(device_id)
        if category == "browser":
            prof.preferred_browser = app_name
        elif category == "editor":
            prof.preferred_editor = app_name
        elif category == "music":
            prof.preferred_music_player = app_name
