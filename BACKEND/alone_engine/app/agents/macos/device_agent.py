"""
ALONE macOS Device Agent
========================
Controls macOS host operations (system volume, brightness, dark mode, wifi, media keys).
"""

from app.agents.macos.device_control import MacOSDeviceController
from app.health.health_monitor import health_monitor

# Re-export MacOSDeviceController as DeviceAgent
DeviceAgent = MacOSDeviceController

device_agent = MacOSDeviceController()
health_monitor.report_status("device_agent", True, "macOS Device Agent operational")
