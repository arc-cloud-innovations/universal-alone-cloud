from typing import Optional
from app.agents.base_agent import BaseAgent
from app.utils.platform import is_macos, is_windows


def get_default_agent() -> BaseAgent:
    """Instantiates and returns the appropriate agent for the active host OS."""
    if is_macos():
        from app.agents.macos.agent import MacOSAgent
        return MacOSAgent()
    elif is_windows():
        from app.agents.windows.agent import WindowsAgent
        return WindowsAgent()
    # Default to macOS agent architecture on Darwin or Unix
    from app.agents.macos.agent import MacOSAgent
    return MacOSAgent()


from app.agents.macos.agent import MacOSAgent
from app.agents.windows.agent import WindowsAgent
from app.agents.universal_ui_agent import UniversalUIAgent


__all__ = ["BaseAgent", "MacOSAgent", "WindowsAgent", "UniversalUIAgent", "get_default_agent"]
