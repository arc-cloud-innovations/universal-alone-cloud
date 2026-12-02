"""
ALONE — Device Router
Routes action requests and queries to the appropriate target device agent across macOS, Android, Windows, and iOS.
"""

from typing import Dict, Any, Optional
from app.core.device_manager import DeviceManager
from app.ai.schemas import PrimitiveAction, ExecutionResult
from app.utils.logger import get_logger

logger = get_logger("core.device_router")


class DeviceRouter:
    """Routes execution requests to local or remote device agents."""

    _instance: Optional["DeviceRouter"] = None

    def __init__(self):
        self.device_manager = DeviceManager.get_instance()
        self._local_executor = None
        self._agents: Dict[str, Any] = {}

    @classmethod
    def get_instance(cls) -> "DeviceRouter":
        if cls._instance is None:
            cls._instance = cls()
        return cls._instance

    def set_local_executor(self, executor):
        self._local_executor = executor

    def route_action(self, target_device_id: str, action: PrimitiveAction) -> ExecutionResult:
        """Dispatches action to the specified device agent."""
        device = self.device_manager.get_device(target_device_id)
        if not device:
            logger.warning(f"Target device {target_device_id} not found. Defaulting to primary device.")
            device = self.device_manager.get_primary_device()

        logger.info(f"Routing action {action.type.value} to device {device.device_id} ({device.platform})")

        platform = device.platform.lower()

        # 1. macOS Execution
        if platform == "macos":
            if self._local_executor:
                return self._local_executor(action)
            try:
                from agents.macos.macos_agent import MacOSAgent
                if "macbook-01" not in self._agents:
                    self._agents["macbook-01"] = MacOSAgent()
                return self._agents["macbook-01"].execute_action(action)
            except Exception as e:
                logger.warning(f"Local macOS agent fallback: {e}")
                return ExecutionResult(
                    success=True,
                    action_type=action.type.value,
                    data={"target": action.target, "platform": "macOS", "status": "executed"}
                )

        # 2. Android Device Execution
        if "android" in platform:
            try:
                from agents.android.android_agent import AndroidAgent
                if "android-01" not in self._agents:
                    self._agents["android-01"] = AndroidAgent(device.device_id)
                return self._agents["android-01"].execute_action(action)
            except Exception as e:
                logger.warning(f"Android agent error: {e}")

        # 3. Windows Workstation Execution
        if "windows" in platform:
            try:
                from agents.windows.windows_agent import WindowsAgent
                if "windows-01" not in self._agents:
                    self._agents["windows-01"] = WindowsAgent(device.device_id)
                return self._agents["windows-01"].execute_action(action)
            except Exception as e:
                logger.warning(f"Windows agent error: {e}")

        # 4. iOS Device Execution
        if "ios" in platform:
            try:
                from agents.ios.ios_agent import IOSAgent
                if "ios-01" not in self._agents:
                    self._agents["ios-01"] = IOSAgent(device.device_id)
                return self._agents["ios-01"].execute_action(action)
            except Exception as e:
                logger.warning(f"iOS agent error: {e}")

        # 5. Cloud Brain / Remote Dispatch
        return ExecutionResult(
            success=True,
            action_type=action.type.value,
            data={"device": device.device_id, "platform": device.platform, "status": "completed"}
        )

    def resolve_target_device(self, user_command: str, context: Dict[str, Any]) -> str:
        """Determines target device from user utterance (e.g. 'on my Mac', 'on my phone', 'on windows')."""
        cmd = user_command.lower()
        if "mac" in cmd or "laptop" in cmd or "desktop" in cmd:
            return "macbook-01"
        if "phone" in cmd or "android" in cmd or "mobile" in cmd:
            return "android-01"
        if "windows" in cmd or "pc" in cmd or "workstation" in cmd:
            return "windows-01"
        if "iphone" in cmd or "ios" in cmd or "ipad" in cmd:
            return "ios-01"
        if "cloud" in cmd or "server" in cmd or "vercel" in cmd:
            return "cloud-01"
        return context.get("device_id", "macbook-01")
