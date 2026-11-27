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
from automation.mac_bridge.acp import AntigravityAcpClient

logger = logging.getLogger("alone_antigravity_bridge")


class AntigravityBridge:
    """Core bridge instance for macOS connecting ALONE directly to agy (ACP + stream-json)."""

    _instance: Optional["AntigravityBridge"] = None

    def __init__(self, workspace_path: Optional[str] = None):
        root = workspace_path or "/Users/revengecompany/AndroidStudioProjects/ARC CLOUD/ALONE"
        self.workspace_manager = AntigravityWorkspaceManager(authorized_roots=[root])
        self.permission_manager = AntigravityPermissionManager()
        self.session_manager = AntigravitySessionManager()
        self.default_process = AntigravityProcessManager(workspace_path=self.workspace_manager.active_workspace)
        self.health_monitor = AntigravityHealthMonitor(self.default_process)
        self.acp_client = AntigravityAcpClient(
            workspace_path=self.workspace_manager.active_workspace,
            permission_callback=self._evaluate_acp_permission,
        )

    async def _evaluate_acp_permission(self, params: Dict[str, Any]) -> bool:
        """Evaluates ACP permission requests against AntigravityPermissionManager."""
        tool_call = params.get("toolCall") or {}
        raw_input = str(tool_call.get("rawInput") or tool_call.get("title") or params)
        return self.permission_manager.is_safe_command(raw_input)

    @classmethod
    def get_instance(cls) -> "AntigravityBridge":
        if cls._instance is None:
            cls._instance = AntigravityBridge()
        return cls._instance

    async def execute_acp_conversation_stream(
        self,
        *,
        task_id: str,
        conversation_id: str,
        goal: str,
        project_id: str = "alone-core",
        resume_session_id: Optional[str] = None,
    ) -> AsyncGenerator[Dict[str, Any], None]:
        """Dispatches a message on a continuous ACP session (reusing conversation context)."""
        yield {
            "event": "automation.task.accepted",
            "task_id": task_id,
            "project_id": project_id,
            "conversation_id": conversation_id,
            "workspace": self.workspace_manager.active_workspace,
            "timestamp_ms": int(time.time() * 1000),
        }

        async for ev in self.acp_client.prompt_stream(
            conversation_id=conversation_id,
            prompt_text=goal,
            resume_session_id=resume_session_id,
        ):
            yield {
                "event": "automation.task.progress",
                "task_id": task_id,
                "conversation_id": conversation_id,
                "data": ev,
                "timestamp_ms": int(time.time() * 1000),
            }

        git_info = self.workspace_manager.get_git_status()
        yield {
            "event": "automation.task.completed",
            "task_id": task_id,
            "conversation_id": conversation_id,
            "git_status": git_info,
            "timestamp_ms": int(time.time() * 1000),
        }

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
