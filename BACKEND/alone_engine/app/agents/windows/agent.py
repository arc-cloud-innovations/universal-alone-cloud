from typing import Dict, Any
from app.agents.base_agent import BaseAgent
from app.agents.windows.system import WindowsSystemScanner
from app.agents.windows.applications import WindowsApplicationController
from app.agents.windows.files import WindowsFileController
from app.agents.windows.terminal import WindowsTerminalController
from app.system.system_context import SystemContext, ApplicationsContext, Capability, PermissionStatus
from app.utils.platform import is_windows


class WindowsAgent(BaseAgent):
    """Device Agent for Windows systems."""

    @property
    def platform_name(self) -> str:
        return "Windows"

    def get_system_context(self) -> SystemContext:
        if not is_windows():
            # Graceful placeholder context when running on non-Windows host
            return SystemContext(
                os=WindowsSystemScanner.get_os_context(),
                device=WindowsSystemScanner.get_device_context(),
                capabilities=self.get_capabilities(),
                permissions=self.get_permissions()
            )

        os_ctx = WindowsSystemScanner.get_os_context()
        device_ctx = WindowsSystemScanner.get_device_context()
        cpu_ctx = WindowsSystemScanner.get_cpu_context()
        gpu_ctx = WindowsSystemScanner.get_gpu_context()
        mem_ctx = WindowsSystemScanner.get_memory_context()
        storage_ctx = WindowsSystemScanner.get_storage_context()
        battery_ctx = WindowsSystemScanner.get_battery_context()

        return SystemContext(
            os=os_ctx,
            device=device_ctx,
            cpu=cpu_ctx,
            gpu=gpu_ctx,
            memory=mem_ctx,
            storage=storage_ctx,
            battery=battery_ctx,
            capabilities=self.get_capabilities(),
            permissions=self.get_permissions()
        )

    def execute_tool(self, tool_name: str, params: Dict[str, Any]) -> Dict[str, Any]:
        if not is_windows():
            return {
                "success": False,
                "message": f"Cannot execute Windows tool '{tool_name}' on non-Windows host."
            }

        if tool_name == "open_app":
            return WindowsApplicationController.open_application(params.get("app_name", ""))
        elif tool_name == "close_app":
            return WindowsApplicationController.close_application(params.get("app_name", ""))
        elif tool_name == "search_files":
            return WindowsFileController.search_files(
                query=params.get("query", ""),
                root_dir=params.get("root_dir", "C:\\")
            )
        elif tool_name == "run_terminal":
            return WindowsTerminalController.run_command(
                command=params.get("command", ""),
                cwd=params.get("cwd", ".")
            )
        return {"success": False, "message": f"Unsupported tool: {tool_name}"}

    def get_capabilities(self) -> Dict[str, bool]:
        return {
            Capability.MICROPHONE.value: True,
            Capability.FILESYSTEM.value: True,
            Capability.TERMINAL.value: True,
            Capability.APPLICATION_CONTROL.value: True,
            Capability.SCREEN_CONTROL.value: False,
            Capability.KEYBOARD.value: False,
            Capability.MOUSE.value: False,
            Capability.NOTIFICATIONS.value: True,
            Capability.CAMERA.value: False
        }

    def get_permissions(self) -> Dict[str, PermissionStatus]:
        return {
            Capability.MICROPHONE.value: PermissionStatus.UNKNOWN,
            Capability.FILESYSTEM.value: PermissionStatus.GRANTED,
            Capability.TERMINAL.value: PermissionStatus.GRANTED,
            Capability.APPLICATION_CONTROL.value: PermissionStatus.GRANTED,
            Capability.SCREEN_CONTROL.value: PermissionStatus.DENIED,
            Capability.KEYBOARD.value: PermissionStatus.DENIED,
            Capability.MOUSE.value: PermissionStatus.DENIED,
            Capability.NOTIFICATIONS.value: PermissionStatus.GRANTED,
            Capability.CAMERA.value: PermissionStatus.DENIED
        }

    def health_check(self) -> Dict[str, Any]:
        return {
            "status": "available" if is_windows() else "inactive_host_mismatch",
            "platform": "Windows",
            "is_current_host": is_windows()
        }
