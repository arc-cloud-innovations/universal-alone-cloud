"""
ALONE — Android Device Agent
Device agent interface for connected Android devices via ADB / Remote RPC.
"""

from typing import Dict, Any, List
from agents.base.device_agent import DeviceAgent
from app.ai.schemas import PrimitiveAction, ExecutionResult


class AndroidAgent(DeviceAgent):
    """Device agent for Android devices managing mobile application states and accessibility."""

    def __init__(self, device_id: str = "android-01"):
        self.device_id = device_id

    def get_device_info(self) -> Dict[str, Any]:
        return {
            "device_id": self.device_id,
            "name": "Android Device",
            "platform": "Android",
            "os_version": "14",
            "architecture": "aarch64"
        }

    def get_capabilities(self) -> List[str]:
        return [
            "application_control",
            "ui_automation",
            "screen_observation",
            "media_control",
            "system_information"
        ]

    def get_permissions(self) -> Dict[str, bool]:
        return {"accessibility": True, "overlay": True, "notifications": True}

    def get_active_application(self) -> str:
        return "com.android.launcher"

    def observe_screen(self) -> Dict[str, Any]:
        return {"platform": "Android", "status": "observed"}

    def execute_action(self, action: PrimitiveAction) -> ExecutionResult:
        return ExecutionResult(success=True, action_type=action.type.value, data={"platform": "Android"})

    def verify_action(self, action: PrimitiveAction, expected_condition: str) -> bool:
        return True

    def get_system_status(self) -> Dict[str, Any]:
        return {"battery": {"percent": 90, "charging": False}, "network": {"connected": True}}

    def request_confirmation(self, title: str, message: str) -> bool:
        return True
