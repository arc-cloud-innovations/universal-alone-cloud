"""Agent Session Manager binding ALONE users, conversations, and GitHub repos."""

import time
import uuid
from dataclasses import dataclass, field
from typing import Dict, Optional


@dataclass
class AgentSession:
    session_id: str
    user_id: str
    alone_conversation_id: str
    repository_name: str
    created_at_ms: int = field(default_factory=lambda: int(time.time() * 1000))
    last_active_ms: int = field(default_factory=lambda: int(time.time() * 1000))
    expires_at_ms: int = field(default_factory=lambda: int(time.time() * 1000) + 3_600_000)
    status: str = "ACTIVE"

    def is_expired(self, now_ms: Optional[int] = None) -> bool:
        now = int(time.time() * 1000) if now_ms is None else now_ms
        return now >= self.expires_at_ms


class AgentSessionManager:
    """Manages Antigravity agent sessions with strict user ownership isolation."""

    def __init__(self) -> None:
        self._sessions: Dict[str, AgentSession] = {}

    def create_or_resume(
        self,
        user_id: str,
        alone_conversation_id: str,
        repository_name: str,
        session_id: Optional[str] = None,
    ) -> AgentSession:
        if session_id and session_id in self._sessions:
            sess = self._sessions[session_id]
            if sess.user_id != user_id:
                raise PermissionError("Cross-user session access denied.")
            if sess.is_expired():
                sess.status = "EXPIRED"
                raise TimeoutError(f"Session {session_id} has expired.")
            sess.last_active_ms = int(time.time() * 1000)
            return sess

        sid = session_id or f"agy_sess_{uuid.uuid4().hex[:12]}"
        sess = AgentSession(
            session_id=sid,
            user_id=user_id,
            alone_conversation_id=alone_conversation_id,
            repository_name=repository_name,
        )
        self._sessions[sid] = sess
        return sess

    def get_session(self, session_id: str, actor_user_id: str) -> AgentSession:
        sess = self._sessions.get(session_id)
        if not sess:
            raise KeyError(f"Unknown session: {session_id}")
        if sess.user_id != actor_user_id:
            raise PermissionError("Cross-user session access denied.")
        return sess
