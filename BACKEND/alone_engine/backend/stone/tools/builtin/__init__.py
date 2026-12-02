"""Builtin Tools package for Stone 2.0 (Section 5)."""
from backend.stone.tools.builtin.calculator import CalculatorTool
from backend.stone.tools.builtin.time import CurrentTimeTool
from backend.stone.tools.builtin.search import WebSearchTool
from backend.stone.tools.builtin.web import WebFetchTool
from backend.stone.tools.builtin.research import DeepResearchTool
from backend.stone.tools.builtin.files import FileReadTool, FileListTool
from backend.stone.tools.builtin.android import (
    AndroidOpenAppTool,
    AndroidGetBatteryTool,
    AndroidGetDeviceInfoTool,
    AndroidGetWifiStateTool,
    AndroidSetFlashlightTool,
    AndroidSearchTool,
    AndroidCaptureScreenTool,
    AndroidTapTool,
    AndroidInputTextTool,
    AndroidInspectScreenTool,
)

__all__ = [
    "CalculatorTool",
    "CurrentTimeTool",
    "WebSearchTool",
    "WebFetchTool",
    "DeepResearchTool",
    "FileReadTool",
    "FileListTool",
    "AndroidOpenAppTool",
    "AndroidGetBatteryTool",
    "AndroidGetDeviceInfoTool",
    "AndroidGetWifiStateTool",
    "AndroidSetFlashlightTool",
    "AndroidSearchTool",
    "AndroidCaptureScreenTool",
    "AndroidTapTool",
    "AndroidInputTextTool",
    "AndroidInspectScreenTool",
]
