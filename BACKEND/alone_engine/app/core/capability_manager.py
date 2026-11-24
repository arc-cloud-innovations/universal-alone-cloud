"""
ALONE — Capability Manager
Tracks and enforces device capabilities and permission boundaries across all registered devices.
"""

from typing import Dict, List, Set, Optional
from pydantic import BaseModel, Field
from app.utils.logger import get_logger

logger = get_logger("core.capability_manager")

class DeviceCapabilities(BaseModel):
    device_id: str
    platform: str
    capabilities: List[str] = Field(default_factory=list)
    permissions: Dict[str, bool] = Field(default_factory=dict)


class CapabilityManager:
    """Manages system capabilities and guarantees Mistral only requests supported primitives."""

    STANDARD_CAPABILITIES = {
        "application_control",
        "ui_automation",
        "screen_observation",
        "keyboard",
        "mouse",
        "filesystem",
        "media_control",
        "system_information",
        "audio_input",
        "audio_output",
        "browser_control",
        "cross_device_sync"
    }

    _instance: Optional["CapabilityManager"] = None

    def __init__(self):
        self._devices: Dict[str, DeviceCapabilities] = {}
        self._register_default_local_device()

    @classmethod
    def get_instance(cls) -> "CapabilityManager":
        if cls._instance is None:
            cls._instance = cls()
        return cls._instance

    def _register_default_local_device(self):
        """Registers the host macOS system as the primary default device."""
        self._devices["macbook-01"] = DeviceCapabilities(
            device_id="macbook-01",
            platform="macOS",
            capabilities=list(self.STANDARD_CAPABILITIES),
            permissions={
                "accessibility": True,
                "screen_recording": True,
                "microphone": True,
                "automation": True,
                "notifications": True
            }
        )

    def register_device(self, device_id: str, platform: str, capabilities: List[str], permissions: Optional[Dict[str, bool]] = None):
        """Registers or updates capabilities reported by a device agent."""
        self._devices[device_id] = DeviceCapabilities(
            device_id=device_id,
            platform=platform,
            capabilities=capabilities,
            permissions=permissions or {}
        )
        logger.info(f"Registered capabilities for device {device_id} ({platform}): {len(capabilities)} features")

    def has_capability(self, capability: str, device_id: str = "macbook-01") -> bool:
        """Verifies whether a specific capability is supported by the target device."""
        dev = self._devices.get(device_id)
        if not dev:
            return False
        return capability in dev.capabilities

    def get_capabilities(self, device_id: str = "macbook-01") -> List[str]:
        dev = self._devices.get(device_id)
        return dev.capabilities if dev else []

    def get_permissions(self, device_id: str = "macbook-01") -> Dict[str, bool]:
        dev = self._devices.get(device_id)
        return dev.permissions if dev else {}
