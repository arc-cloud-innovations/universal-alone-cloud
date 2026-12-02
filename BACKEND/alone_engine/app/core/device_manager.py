"""
ALONE — Device Manager
Tracks authenticated cross-device registry, connectivity states, active applications, and presence telemetry.
"""

import time
from typing import Dict, List, Optional
from pydantic import BaseModel, Field
from app.utils.logger import get_logger

logger = get_logger("core.device_manager")


class DeviceInfo(BaseModel):
    device_id: str
    device_name: str
    platform: str  # macOS, Android, Windows, iOS
    online_status: bool = True
    active_application: Optional[str] = None
    capabilities: List[str] = Field(default_factory=list)
    permissions: Dict[str, bool] = Field(default_factory=dict)
    last_seen: float = Field(default_factory=time.time)
    current_task_id: Optional[str] = None
    connection_status: str = "connected"


class DeviceManager:
    """Manages the cluster of authenticated devices under the user's ALONE ecosystem."""

    _instance: Optional["DeviceManager"] = None

    def __init__(self):
        self._devices: Dict[str, DeviceInfo] = {}
        self._primary_device_id = "macbook-01"
        self._init_local_device()

    @classmethod
    def get_instance(cls) -> "DeviceManager":
        if cls._instance is None:
            cls._instance = cls()
        return cls._instance

    def _init_local_device(self):
        """Initializes default cross-device ecosystem (macOS, Android, Windows, iOS, Cloud)."""
        self._devices[self._primary_device_id] = DeviceInfo(
            device_id=self._primary_device_id,
            device_name="My MacBook Pro",
            platform="macOS",
            online_status=True,
            active_application="Finder",
            capabilities=[
                "application_control",
                "ui_automation",
                "screen_observation",
                "keyboard",
                "mouse",
                "filesystem",
                "media_control",
                "terminal",
                "system_information",
                "browser_control"
            ],
            permissions={"accessibility": True, "microphone": True, "automation": True}
        )
        self._devices["android-01"] = DeviceInfo(
            device_id="android-01",
            device_name="Android Phone (Pixel/Galaxy)",
            platform="Android",
            online_status=True,
            active_application="com.android.launcher",
            capabilities=[
                "application_control",
                "ui_automation",
                "touch_gestures",
                "screen_observation",
                "media_control",
                "notifications",
                "clipboard",
                "camera",
                "location",
                "system_information"
            ],
            permissions={"accessibility": True, "overlay": True, "notifications": True}
        )
        self._devices["windows-01"] = DeviceInfo(
            device_id="windows-01",
            device_name="Windows Workstation",
            platform="Windows",
            online_status=True,
            active_application="explorer.exe",
            capabilities=[
                "application_control",
                "ui_automation",
                "powershell",
                "screen_observation",
                "keyboard",
                "mouse",
                "filesystem",
                "media_control",
                "system_information"
            ],
            permissions={"ui_access": True, "admin": True}
        )
        self._devices["ios-01"] = DeviceInfo(
            device_id="ios-01",
            device_name="Apple iPhone",
            platform="iOS",
            online_status=True,
            active_application="SpringBoard",
            capabilities=[
                "shortcuts_automation",
                "notifications",
                "media_control",
                "clipboard",
                "system_information"
            ],
            permissions={"notifications": True}
        )
        self._devices["cloud-01"] = DeviceInfo(
            device_id="cloud-01",
            device_name="ALONE Mistral Cloud Brain (Vercel)",
            platform="Cloud / Vercel",
            online_status=True,
            active_application="FastAPI Serverless",
            capabilities=[
                "mistral_reasoning",
                "multi_step_planning",
                "web_search",
                "multilingual_speech",
                "knowledge_synthesis",
                "cross_device_dispatch"
            ],
            permissions={"cloud_network": True, "ai_inference": True}
        )

    def register_or_update(self, device_info: DeviceInfo):
        self._devices[device_info.device_id] = device_info
        logger.info(f"Updated device registry for {device_info.device_name} ({device_info.platform})")

    def get_device(self, device_id: str) -> Optional[DeviceInfo]:
        return self._devices.get(device_id)

    def get_primary_device(self) -> DeviceInfo:
        return self._devices.get(self._primary_device_id) or list(self._devices.values())[0]

    def list_devices(self) -> List[DeviceInfo]:
        return list(self._devices.values())

    def update_active_application(self, device_id: str, app_name: str):
        dev = self._devices.get(device_id)
        if dev:
            dev.active_application = app_name
            dev.last_seen = time.time()
