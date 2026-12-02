"""ALONE — Antigravity Runtime Adapter (EXISTING_MAC_AGENT vs REMOTE_AGENT)."""

from enum import Enum
from typing import Any, Dict


class RuntimeMode(str, Enum):
    EXISTING_MAC_AGENT = "EXISTING_MAC_AGENT"
    REMOTE_AGENT = "REMOTE_AGENT"


def check_runtime_capability(runtime_mode: str) -> Dict[str, Any]:
    """Validates supported headless execution capability without fabricating remote APIs."""
    mode = (runtime_mode or RuntimeMode.EXISTING_MAC_AGENT.value).upper()
    if mode == RuntimeMode.EXISTING_MAC_AGENT.value:
        return {
            "runtime_mode": mode,
            "supported_headless": True,
            "provider": "agy-acp",
            "detail": "Headless ACP stdio server via persistent Mac Agent Daemon (IDE GUI not required).",
        }
    if mode == RuntimeMode.REMOTE_AGENT.value:
        return {
            "runtime_mode": mode,
            "supported_headless": False,
            "provider": "agy-remote-agent",
            "error_code": "REMOTE_AGENT_UNSUPPORTED_HEADLESS",
            "detail": "agy v1.5.17 reports '--remote-agent does not support --print yet' and exposes no public server-to-server API.",
        }
    return {
        "runtime_mode": mode,
        "supported_headless": False,
        "error_code": "UNKNOWN_RUNTIME_MODE",
        "detail": f"Unsupported runtime_mode: {mode}",
    }
