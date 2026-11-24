"""
ALONE — Device Agent Base Interface
Abstract definition for native platform agents (macOS, Android, Windows, iOS).
"""

from abc import ABC, abstractmethod
from typing import Dict, Any, List, Optional
from app.ai.schemas import PrimitiveAction, ExecutionResult


class DeviceAgent(ABC):
    """Universal device agent contract across operating systems."""

    @abstractmethod
    def get_device_info(self) -> Dict[str, Any]:
        """Returns hardware, OS version, and device identification."""
        pass

    @abstractmethod
    def get_capabilities(self) -> List[str]:
        """Returns supported primitive capabilities."""
        pass

    @abstractmethod
    def get_permissions(self) -> Dict[str, bool]:
        """Returns OS permission grant states."""
        pass

    @abstractmethod
    def get_active_application(self) -> str:
        """Returns the name and bundle of the frontmost focused application."""
        pass

    @abstractmethod
    def observe_screen(self) -> Dict[str, Any]:
        """Captures window hierarchies and visual bounds."""
        pass

    @abstractmethod
    def execute_action(self, action: PrimitiveAction) -> ExecutionResult:
        """Executes a single primitive action on this device."""
        pass

    @abstractmethod
    def verify_action(self, action: PrimitiveAction, expected_condition: str) -> bool:
        """Verifies if an action produced the intended OS or UI state."""
        pass

    @abstractmethod
    def get_system_status(self) -> Dict[str, Any]:
        """Returns CPU, RAM, battery, and network status."""
        pass

    @abstractmethod
    def request_confirmation(self, title: str, message: str) -> bool:
        """Prompts the user for explicit confirmation on destructive actions."""
        pass
