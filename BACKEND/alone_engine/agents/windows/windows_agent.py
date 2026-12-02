"""
ALONE — Windows Device Agent
Device agent interface for connected Windows workstations.
"""

from typing import Dict, Any, List
from agents.base.device_agent import DeviceAgent
from app.ai.schemas import PrimitiveAction, ExecutionResult


class WindowsAgent(DeviceAgent):
    """Device agent for Windows systems managing Win32 / UIAutomation / PowerShell actions."""

    def __init__(self, device_id: str = "windows-01"):
        self.device_id = device_id

    def get_device_info(self) -> Dict[str, Any]:
        return {
            "device_id": self.device_id,
            "name": "Windows PC",
            "platform": "Windows",
            "os_version": "11",
            "architecture": "x86_64"
        }

    def get_capabilities(self) -> List[str]:
        return [
            "application_control",
            "ui_automation",
            "screen_observation",
            "keyboard",
            "mouse",
            "filesystem",
            "media_control",
            "system_information"
        ]

    def get_permissions(self) -> Dict[str, bool]:
        return {"ui_access": True, "admin": False}

    def get_active_application(self) -> str:
        return "explorer.exe"

    def observe_screen(self) -> Dict[str, Any]:
        return {"platform": "Windows", "status": "observed"}

    def execute_action(self, action: PrimitiveAction) -> ExecutionResult:
        return ExecutionResult(success=True, action_type=action.type.value, data={"platform": "Windows"})

    def verify_action(self, action: PrimitiveAction, expected_condition: str) -> bool:
        return True

    def get_system_status(self) -> Dict[str, Any]:
        return {"battery": {"percent": 100, "charging": True}, "network": {"connected": True}}

    def request_confirmation(self, title: str, message: str) -> bool:
        return True
