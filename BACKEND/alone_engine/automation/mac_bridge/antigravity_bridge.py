"""
ALONE — Antigravity Bridge Coordinator.
Unified facade tying together:
- AntigravityProcessManager
- AntigravitySessionManager
- AntigravityStreamParser
- AntigravityWorkspaceManager
- AntigravityPermissionManager
- AntigravityHealthMonitor
Exposes high-level execution methods for tasks arriving from Android / Backend.
"""

import asyncio
import logging
import os
import subprocess
import time
from typing import Any, AsyncGenerator, Dict, List, Optional
from automation.mac_bridge.antigravity_health_monitor import AntigravityHealthMonitor
from automation.mac_bridge.antigravity_permission_manager import AntigravityPermissionManager
from automation.mac_bridge.antigravity_process_manager import AntigravityProcessManager
from automation.mac_bridge.antigravity_session_manager import AntigravitySessionManager
from automation.mac_bridge.antigravity_workspace_manager import AntigravityWorkspaceManager

logger = logging.getLogger("alone_antigravity_bridge")


class AntigravityBridge:
    """Core bridge instance for macOS connecting ALONE directly to agy."""

    _instance: Optional["AntigravityBridge"] = None

    def __init__(self, workspace_path: Optional[str] = None):
        root = workspace_path or "/Users/revengecompany/AndroidStudioProjects/ARC CLOUD/ALONE"
        self.workspace_manager = AntigravityWorkspaceManager(authorized_roots=[root])
        self.permission_manager = AntigravityPermissionManager()
        self.session_manager = AntigravitySessionManager()
        self.default_process = AntigravityProcessManager(workspace_path=self.workspace_manager.active_workspace)
        self.health_monitor = AntigravityHealthMonitor(self.default_process)

    @classmethod
    def get_instance(cls) -> "AntigravityBridge":
        if cls._instance is None:
            cls._instance = AntigravityBridge()
        return cls._instance

    async def execute_task_stream(
        self,
        task_id: str,
        goal: str,
        project_id: str = "alone-core",
        session_id: Optional[str] = None,
    ) -> AsyncGenerator[Dict[str, Any], None]:
        """Dispatches an instruction to agy and yields structured execution events."""
        sess_key = session_id or f"sess_{project_id}"
        session = self.session_manager.get_or_create_session(
            session_id=sess_key,
            project_id=project_id,
            workspace_path=self.workspace_manager.active_workspace,
        )

        logger.info(f"Dispatching task {task_id} to Antigravity CLI for goal: {goal}")
        yield {
            "event": "automation.task.accepted",
            "task_id": task_id,
            "project_id": project_id,
            "workspace": session.workspace_path,
            "timestamp_ms": int(time.time() * 1000),
        }

        # Submit turn to persistent agy process and stream events
        async for event in session.process_manager.send_prompt_and_stream(goal):
            yield {
                "event": "automation.task.progress",
                "task_id": task_id,
                "data": event,
                "timestamp_ms": int(time.time() * 1000),
            }

        # Measure real git diff after agy turn
        git_info = self.workspace_manager.get_git_status()
        yield {
            "event": "automation.task.completed",
            "task_id": task_id,
            "git_status": git_info,
            "timestamp_ms": int(time.time() * 1000),
        }
