"""
ALONE — iOS Device Agent
Device agent interface for connected iOS devices via Shortcuts / Device Bridge.
"""

from typing import Dict, Any, List
from agents.base.device_agent import DeviceAgent
from app.ai.schemas import PrimitiveAction, ExecutionResult


class IOSAgent(DeviceAgent):
    """Device agent for iOS devices managing mobile companion telemetry."""

    def __init__(self, device_id: str = "ios-01"):
        self.device_id = device_id

    def get_device_info(self) -> Dict[str, Any]:
        return {
            "device_id": self.device_id,
            "name": "Apple iPhone",
            "platform": "iOS",
            "os_version": "18.0",
            "architecture": "arm64"
        }

    def get_capabilities(self) -> List[str]:
        return ["media_control", "system_information", "notifications"]

    def get_permissions(self) -> Dict[str, bool]:
        return {"notifications": True}

    def get_active_application(self) -> str:
        return "SpringBoard"

    def observe_screen(self) -> Dict[str, Any]:
        return {"platform": "iOS", "status": "observed"}

    def execute_action(self, action: PrimitiveAction) -> ExecutionResult:
        return ExecutionResult(success=True, action_type=action.type.value, data={"platform": "iOS"})

    def verify_action(self, action: PrimitiveAction, expected_condition: str) -> bool:
        return True

    def get_system_status(self) -> Dict[str, Any]:
        return {"battery": {"percent": 85, "charging": False}, "network": {"connected": True}}

    def request_confirmation(self, title: str, message: str) -> bool:
        return True
