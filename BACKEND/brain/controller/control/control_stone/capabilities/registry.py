"""
Android Capability Registry for CONTROL STONE 1.0.
Tracks supported system operations, required permissions, and AppFunctions support.
Every capability explicitly reports its operational availability status.
"""

from typing import Dict, Any, List, Optional
from brain.schemas.control.models import CapabilityStatus


class AndroidCapabilityRegistry:
    """Central authority on what the current Android OS environment and permissions allow."""

    def __init__(self, api_level: int = 36):
        self.api_level = api_level
        self._capabilities = self._build_capabilities()

    def _build_capabilities(self) -> Dict[str, Dict[str, Any]]:
        return {
            "launch_app": {
                "status": CapabilityStatus.SUPPORTED,
                "required_permissions": [],
                "description": "Launch installed applications via Intent/PackageManager"
            },
            "switch_app": {
                "status": CapabilityStatus.SUPPORTED,
                "required_permissions": [],
                "description": "Switch foreground task"
            },
            "back": {
                "status": CapabilityStatus.SUPPORTED,
                "required_permissions": [],
                "description": "Simulate system back navigation"
            },
            "home": {
                "status": CapabilityStatus.SUPPORTED,
                "required_permissions": [],
                "description": "Navigate to system home launcher"
            },
            "tap": {
                "status": CapabilityStatus.SUPPORTED,
                "required_permissions": [],
                "description": "Tap UI element"
            },
            "type_text": {
                "status": CapabilityStatus.SUPPORTED,
                "required_permissions": [],
                "description": "Type text into focused element"
            },
            "submit": {
                "status": CapabilityStatus.SUPPORTED,
                "required_permissions": [],
                "description": "Submit input form"
            },
            "scroll": {
                "status": CapabilityStatus.SUPPORTED,
                "required_permissions": [],
                "description": "Scroll current window"
            },
            "swipe": {
                "status": CapabilityStatus.SUPPORTED,
                "required_permissions": [],
                "description": "Perform directional swipe"
            },
            "find_element": {
                "status": CapabilityStatus.SUPPORTED,
                "required_permissions": [],
                "description": "Find element in active hierarchy"
            },
            "observe_screen": {
                "status": CapabilityStatus.SUPPORTED,
                "required_permissions": [],
                "description": "Inspect active activity and foreground window semantics"
            },
            "send_notification": {
                "status": CapabilityStatus.REQUIRES_PERMISSION,
                "required_permissions": ["android.permission.POST_NOTIFICATIONS"],
                "description": "Deliver local and push alerts"
            },
            "read_device_info": {
                "status": CapabilityStatus.SUPPORTED,
                "required_permissions": [],
                "description": "Read battery, memory, network, and hardware telemetry"
            },
            "change_setting": {
                "status": CapabilityStatus.REQUIRES_PERMISSION,
                "required_permissions": ["android.permission.WRITE_SETTINGS"],
                "description": "Modify system preferences (Wi-Fi, Bluetooth, Volume)"
            },
            "file_operation": {
                "status": CapabilityStatus.SUPPORTED,
                "required_permissions": [],
                "description": "Access app sandbox and public media storage"
            },
            "app_function_call": {
                "status": CapabilityStatus.SUPPORTED if self.api_level >= 36 else CapabilityStatus.UNSUPPORTED,
                "required_permissions": [],
                "description": "Android 16+ AppFunctions callable agentic capabilities"
            }
        }

    ALIASES = {
        "app_functions": "app_function_call",
        "settings_access": "change_setting",
        "device_information": "read_device_info",
        "notifications": "send_notification",
        "file_access": "file_operation",
        "screen_observation": "observe_screen",
    }

    def check_capability(self, capability_name: str) -> CapabilityStatus:
        canonical = self.ALIASES.get(capability_name, capability_name)
        info = self._capabilities.get(canonical)
        if not info:
            return CapabilityStatus.UNSUPPORTED
        return info["status"]

    def get_required_permissions(self, capability_name: str) -> List[str]:
        info = self._capabilities.get(capability_name)
        return info.get("required_permissions", []) if info else []
