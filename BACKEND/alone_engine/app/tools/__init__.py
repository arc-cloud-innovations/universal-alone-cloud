from app.tools.base import Tool
from app.tools.registry import ToolRegistry
from app.tools.system_tools import GetRamTool, GetSystemInfoTool, GetCpuUsageTool, GetStorageTool, GetBatteryStatusTool
from app.tools.application_tools import (
    OpenAppTool, CloseAppTool, GetRunningAppsTool, GetInstalledAppsTool,
    ActiveWindowTaskTool
)
from app.tools.file_tools import SearchFilesTool
from app.tools.terminal_tools import RunTerminalTool
from app.tools.browser_tools import (
    BrowserSearchTool, OpenUrlTool, BrowserControlTool,
    ScreenScrollTool, ScreenClickTool, MediaControlTool, WindowControlTool
)
from app.tools.ui_control_tool import DynamicUIControlTool
from app.tools.device_tools import (
    WifiControlTool, BluetoothControlTool, VolumeControlTool,
    BrightnessControlTool, DarkModeControlTool, DevicePowerTool, DeviceOverviewTool
)
from app.tools.frame_tools import MarkedFrameControlTool, MarkScreenToolsTool
from app.tools.notes_tool import NotesControlTool


def get_default_tool_registry() -> ToolRegistry:
    """Builds and populates the default tool catalog."""
    registry = ToolRegistry()
    registry.register(GetRamTool())
    registry.register(GetSystemInfoTool())
    registry.register(GetCpuUsageTool())
    registry.register(GetStorageTool())
    registry.register(GetBatteryStatusTool())
    registry.register(OpenAppTool())
    registry.register(CloseAppTool())
    registry.register(GetRunningAppsTool())
    registry.register(GetInstalledAppsTool())
    registry.register(ActiveWindowTaskTool())
    registry.register(SearchFilesTool())
    registry.register(RunTerminalTool())
    registry.register(BrowserSearchTool())
    registry.register(OpenUrlTool())
    registry.register(BrowserControlTool())
    registry.register(ScreenScrollTool())
    registry.register(ScreenClickTool())
    registry.register(MediaControlTool())
    registry.register(WindowControlTool())
    registry.register(DynamicUIControlTool())
    registry.register(WifiControlTool())
    registry.register(BluetoothControlTool())
    registry.register(VolumeControlTool())
    registry.register(BrightnessControlTool())
    registry.register(DarkModeControlTool())
    registry.register(DevicePowerTool())
    registry.register(DeviceOverviewTool())
    registry.register(MarkedFrameControlTool())
    registry.register(MarkScreenToolsTool())
    registry.register(NotesControlTool())
    return registry


__all__ = [
    "Tool",
    "ToolRegistry",
    "GetRamTool",
    "GetSystemInfoTool",
    "GetCpuUsageTool",
    "GetStorageTool",
    "GetBatteryStatusTool",
    "OpenAppTool",
    "CloseAppTool",
    "GetRunningAppsTool",
    "GetInstalledAppsTool",
    "SearchFilesTool",
    "RunTerminalTool",
    "BrowserSearchTool",
    "OpenUrlTool",
    "BrowserControlTool",
    "ScreenScrollTool",
    "ScreenClickTool",
    "MediaControlTool",
    "WindowControlTool",
    "get_default_tool_registry",
]

