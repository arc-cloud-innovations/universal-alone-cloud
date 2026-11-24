"""
ALONE Tools - Device Control Tools
Exposes Wi-Fi, Bluetooth, Audio Volume, Display Brightness, Dark Mode, and Power operations
to the ALONE Tool Registry and AI Planner.
"""

from typing import Dict, Any, List, Optional
from app.tools.base import Tool
from app.agents.base_agent import BaseAgent
from app.system.system_context import Capability


class WifiControlTool(Tool):
    @property
    def name(self) -> str:
        return "wifi_control"

    @property
    def description(self) -> str:
        return "Turns device Wi-Fi on or off, toggles connection, or checks current Wi-Fi status and network SSID."

    @property
    def parameters(self) -> Dict[str, Any]:
        return {
            "type": "object",
            "properties": {
                "action": {
                    "type": "string",
                    "description": "Action to perform: 'on', 'off', 'toggle', or 'status'.",
                    "enum": ["on", "off", "toggle", "status"]
                }
            },
            "required": ["action"]
        }

    @property
    def required_capabilities(self) -> List[str]:
        return []

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        action = kwargs.get("action", kwargs.get("state", "status"))
        return agent.execute_tool("wifi_control", {"action": action})


class BluetoothControlTool(Tool):
    @property
    def name(self) -> str:
        return "bluetooth_control"

    @property
    def description(self) -> str:
        return "Turns device Bluetooth on or off, toggles Bluetooth state, or checks current Bluetooth power."

    @property
    def parameters(self) -> Dict[str, Any]:
        return {
            "type": "object",
            "properties": {
                "action": {
                    "type": "string",
                    "description": "Action to perform: 'on', 'off', 'toggle', or 'status'.",
                    "enum": ["on", "off", "toggle", "status"]
                }
            },
            "required": ["action"]
        }

    @property
    def required_capabilities(self) -> List[str]:
        return []

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        action = kwargs.get("action", kwargs.get("state", "status"))
        return agent.execute_tool("bluetooth_control", {"action": action})


class VolumeControlTool(Tool):
    @property
    def name(self) -> str:
        return "volume_control"

    @property
    def description(self) -> str:
        return "Adjusts system speaker volume: set level (0-100), volume up, volume down, mute, or unmute."

    @property
    def parameters(self) -> Dict[str, Any]:
        return {
            "type": "object",
            "properties": {
                "action": {
                    "type": "string",
                    "description": "Action: 'set', 'up', 'down', 'mute', 'unmute', 'toggle_mute', or 'get'.",
                    "enum": ["set", "up", "down", "mute", "unmute", "toggle_mute", "get"]
                },
                "level": {
                    "type": "integer",
                    "description": "Volume percentage level (0 to 100) when action is 'set', or amount to adjust."
                }
            },
            "required": ["action"]
        }

    @property
    def required_capabilities(self) -> List[str]:
        return []

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        action = kwargs.get("action", "get")
        level = kwargs.get("level")
        return agent.execute_tool("volume_control", {"action": action, "level": level})


class BrightnessControlTool(Tool):
    @property
    def name(self) -> str:
        return "brightness_control"

    @property
    def description(self) -> str:
        return "Adjusts screen display brightness: set percentage (0-100), brightness up, down, max, or min."

    @property
    def parameters(self) -> Dict[str, Any]:
        return {
            "type": "object",
            "properties": {
                "action": {
                    "type": "string",
                    "description": "Action: 'set', 'up', 'down', 'max', 'min', or 'get'.",
                    "enum": ["set", "up", "down", "max", "min", "get"]
                },
                "level": {
                    "type": "integer",
                    "description": "Brightness percentage (10 to 100) when action is 'set', or delta amount."
                }
            },
            "required": ["action"]
        }

    @property
    def required_capabilities(self) -> List[str]:
        return []

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        action = kwargs.get("action", "get")
        level = kwargs.get("level")
        return agent.execute_tool("brightness_control", {"action": action, "level": level})


class DarkModeControlTool(Tool):
    @property
    def name(self) -> str:
        return "dark_mode_control"

    @property
    def description(self) -> str:
        return "Toggles or sets macOS appearance between Dark Mode and Light Mode."

    @property
    def parameters(self) -> Dict[str, Any]:
        return {
            "type": "object",
            "properties": {
                "action": {
                    "type": "string",
                    "description": "Action: 'on' (Dark), 'off' (Light), 'toggle', or 'status'.",
                    "enum": ["on", "off", "toggle", "status"]
                }
            },
            "required": ["action"]
        }

    @property
    def required_capabilities(self) -> List[str]:
        return []

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        action = kwargs.get("action", "toggle")
        return agent.execute_tool("dark_mode_control", {"action": action})


class DevicePowerTool(Tool):
    @property
    def name(self) -> str:
        return "device_power"

    @property
    def description(self) -> str:
        return "Controls device power and security: lock screen, sleep device, display sleep, restart, or shut down / power off."

    @property
    def parameters(self) -> Dict[str, Any]:
        return {
            "type": "object",
            "properties": {
                "action": {
                    "type": "string",
                    "description": "Power action: 'lock', 'sleep', 'display_sleep', 'restart', or 'shutdown'.",
                    "enum": ["lock", "sleep", "display_sleep", "restart", "shutdown"]
                }
            },
            "required": ["action"]
        }

    @property
    def required_capabilities(self) -> List[str]:
        return [Capability.APPLICATION_CONTROL.value]

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        action = kwargs.get("action", "lock")
        return agent.execute_tool("device_power", {"action": action})


class DeviceOverviewTool(Tool):
    @property
    def name(self) -> str:
        return "device_overview"

    @property
    def description(self) -> str:
        return "Returns a comprehensive top-to-bottom overview of all device hardware controls: Wi-Fi, Bluetooth, Volume, Brightness, Appearance, and Battery."

    @property
    def parameters(self) -> Dict[str, Any]:
        return {"type": "object", "properties": {}, "required": []}

    @property
    def required_capabilities(self) -> List[str]:
        return []

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        return agent.execute_tool("device_overview", {})
