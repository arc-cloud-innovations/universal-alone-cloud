"""
ALONE — Antigravity Session Manager.
Maintains session state, associates tasks with Antigravity conversation IDs,
and ensures session continuity between multi-turn user requests.
"""

import time
from dataclasses import dataclass, field
from typing import Dict, List, Optional
from automation.mac_bridge.antigravity_process_manager import AntigravityProcessManager


@dataclass
class AgentSession:
    session_id: str
    project_id: str
    workspace_path: str
    process_manager: AntigravityProcessManager
    conversation_id: Optional[str] = None
    created_at_ms: int = field(default_factory=lambda: int(time.time() * 1000))
    last_active_ms: int = field(default_factory=lambda: int(time.time() * 1000))


class AntigravitySessionManager:
    """Coordinates active development sessions across projects."""

    def __init__(self):
        self._sessions: Dict[str, AgentSession] = {}

    def get_or_create_session(
        self, session_id: str, project_id: str, workspace_path: str
    ) -> AgentSession:
        if session_id in self._sessions:
            sess = self._sessions[session_id]
            sess.last_active_ms = int(time.time() * 1000)
            return sess

        proc = AntigravityProcessManager(workspace_path=workspace_path)
        sess = AgentSession(
            session_id=session_id,
            project_id=project_id,
            workspace_path=workspace_path,
            process_manager=proc,
        )
        self._sessions[session_id] = sess
        return sess

    def get_session(self, session_id: str) -> Optional[AgentSession]:
        return self._sessions.get(session_id)

    async def close_session(self, session_id: str) -> None:
        sess = self._sessions.pop(session_id, None)
        if sess:
            await sess.process_manager.terminate()
