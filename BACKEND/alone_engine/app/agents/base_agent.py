from abc import ABC, abstractmethod
from typing import Dict, Any, List
from app.system.system_context import SystemContext, PermissionStatus


class BaseAgent(ABC):
    """Abstract Base Class for all ALONE platform agents (macOS, Windows, Android, iOS)."""

    @property
    @abstractmethod
    def platform_name(self) -> str:
        """Returns the platform name (e.g. 'macOS', 'Windows')."""
        pass

    @abstractmethod
    def get_system_context(self) -> SystemContext:
        """Scans and returns the current hardware and system context."""
        pass

    @abstractmethod
    def execute_tool(self, tool_name: str, params: Dict[str, Any]) -> Dict[str, Any]:
        """Executes an authorized platform-specific tool operation."""
        pass

    @abstractmethod
    def get_capabilities(self) -> Dict[str, bool]:
        """Returns available platform capabilities."""
        pass

    @abstractmethod
    def get_permissions(self) -> Dict[str, PermissionStatus]:
        """Returns current authorization states for capabilities."""
        pass

    @abstractmethod
    def health_check(self) -> Dict[str, Any]:
        """Performs a diagnostic health check of the agent."""
        pass
