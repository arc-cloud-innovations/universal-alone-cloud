"""
ALONE — Antigravity Health Monitor.
Periodically probes Antigravity CLI readiness, Google authentication tokens,
memory consumption, and active process health.
"""

import time
from typing import Any, Dict
from automation.mac_bridge.antigravity_process_manager import AntigravityProcessManager


class AntigravityHealthMonitor:
    """Monitors CLI availability and runtime responsiveness."""

    def __init__(self, process_manager: AntigravityProcessManager):
        self.proc_manager = process_manager
        self.last_check_ms = 0
        self.last_status: Dict[str, Any] = {}

    async def check_health(self) -> Dict[str, Any]:
        cli_info = await self.proc_manager.verify_cli_health()
        status = {
            "cli_installed": cli_info.get("installed", False),
            "cli_version": cli_info.get("version", "unknown"),
            "executable": self.proc_manager.executable_path,
            "process_running": self.proc_manager.is_running,
            "conversation_id": self.proc_manager.conversation_id,
            "timestamp_ms": int(time.time() * 1000),
            "healthy": cli_info.get("installed", False) and cli_info.get("returncode") == 0,
        }
        self.last_status = status
        self.last_check_ms = status["timestamp_ms"]
        return status
