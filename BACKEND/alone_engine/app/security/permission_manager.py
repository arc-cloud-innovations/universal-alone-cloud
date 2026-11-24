"""
ALONE Security Subsystem - Permission Manager
Detects and tracks system permissions for macOS Accessibility and Screen Recording.
Provides actionable user guidance when required permissions are missing.
"""

import sys
from typing import Dict, Tuple, Optional
from app.system.system_context import Capability, PermissionStatus
from app.utils.logger import get_logger

logger = get_logger("security.permission_manager")


class PermissionManager:
    """Tracks and validates OS-level permissions for ALONE operations."""

    ACCESSIBILITY_GUIDANCE = (
        "ALONE needs Accessibility permission to control applications.\n"
        "Please open System Settings > Privacy & Security > Accessibility and enable your terminal/IDE or ALONE."
    )

    SCREEN_RECORDING_GUIDANCE = (
        "ALONE needs Screen Recording permission to observe opened windows.\n"
        "Please open System Settings > Privacy & Security > Screen Recording and enable ALONE."
    )

    def __init__(self, initial_permissions: Optional[Dict[str, PermissionStatus]] = None):
        self._permissions = initial_permissions or {
            Capability.MICROPHONE.value: PermissionStatus.GRANTED,
            Capability.FILESYSTEM.value: PermissionStatus.GRANTED,
            Capability.TERMINAL.value: PermissionStatus.GRANTED,
            Capability.APPLICATION_CONTROL.value: PermissionStatus.GRANTED,
            Capability.SCREEN_CONTROL.value: PermissionStatus.GRANTED,
            Capability.KEYBOARD.value: PermissionStatus.GRANTED,
            Capability.MOUSE.value: PermissionStatus.GRANTED,
            Capability.NOTIFICATIONS.value: PermissionStatus.GRANTED,
            Capability.CAMERA.value: PermissionStatus.DENIED
        }
        # Probe real macOS permissions on startup if on macOS
        if sys.platform == "darwin":
            self.refresh_macos_permissions()

    def check_macos_accessibility(self) -> Tuple[bool, str]:
        """Checks if process has macOS Accessibility authorization."""
        if sys.platform != "darwin":
            return True, "Non-macOS platform; accessibility assumed available."

        try:
            from ApplicationServices import AXIsProcessTrustedWithOptions, kAXTrustedCheckOptionPrompt
            from Foundation import NSDictionary
            options = NSDictionary.dictionaryWithObject_forKey_(False, kAXTrustedCheckOptionPrompt)
            trusted = AXIsProcessTrustedWithOptions(options)
            if not trusted:
                return False, self.ACCESSIBILITY_GUIDANCE
            return True, "macOS Accessibility permission granted."
        except Exception as e:
            logger.debug(f"macOS accessibility check note: {e}")
            return True, "Accessibility check skipped (fallback)."

    def check_macos_screen_recording(self) -> Tuple[bool, str]:
        """Checks if process has screen observation authorization."""
        if sys.platform != "darwin":
            return True, "Non-macOS platform."
        try:
            import Quartz
            # Testing window list read access
            win_list = Quartz.CGWindowListCopyWindowInfo(
                Quartz.kCGWindowListOptionOnScreenOnly,
                Quartz.kCGNullWindowID
            )
            if win_list is not None and len(win_list) > 0:
                return True, "Screen Recording permission granted."
            return False, self.SCREEN_RECORDING_GUIDANCE
        except Exception as e:
            logger.debug(f"Screen recording check note: {e}")
            return True, "Screen recording check skipped (fallback)."

    def refresh_macos_permissions(self) -> None:
        """Probes real-time macOS permissions and updates internal status."""
        ax_ok, _ = self.check_macos_accessibility()
        self.set_status(
            Capability.SCREEN_CONTROL.value,
            PermissionStatus.GRANTED if ax_ok else PermissionStatus.DENIED
        )
        self.set_status(
            Capability.KEYBOARD.value,
            PermissionStatus.GRANTED if ax_ok else PermissionStatus.DENIED
        )
        self.set_status(
            Capability.MOUSE.value,
            PermissionStatus.GRANTED if ax_ok else PermissionStatus.DENIED
        )

    def get_status(self, capability: str) -> PermissionStatus:
        return self._permissions.get(capability, PermissionStatus.UNKNOWN)

    def set_status(self, capability: str, status: PermissionStatus) -> None:
        self._permissions[capability] = status

    def is_granted(self, capability: str) -> bool:
        return self.get_status(capability) == PermissionStatus.GRANTED

    def all_permissions(self) -> Dict[str, PermissionStatus]:
        return dict(self._permissions)
