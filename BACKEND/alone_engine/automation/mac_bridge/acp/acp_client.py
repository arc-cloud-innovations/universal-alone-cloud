"""ALONE — Antigravity ACP Client, Session Manager & Event Normalizer."""

import asyncio
import logging
import time
from typing import Any, AsyncGenerator, Awaitable, Callable, Dict, Optional
from automation.mac_bridge.acp.acp_transport import AcpJsonRpcTransport, AcpProcessManager

logger = logging.getLogger("alone.acp.client")


class AcpSessionManager:
    """Maps ALONE conversation_id <-> Antigravity ACP session_id."""

    def __init__(self):
        self._conv_to_session: Dict[str, str] = {}

    def get_session_id(self, conversation_id: str) -> Optional[str]:
        return self._conv_to_session.get(conversation_id)

    def bind(self, conversation_id: str, session_id: str) -> None:
        self._conv_to_session[conversation_id] = session_id

    def unbind(self, conversation_id: str) -> None:
        self._conv_to_session.pop(conversation_id, None)


class AntigravityAcpClient:
    """High-level ACP client for continuous conversations, streaming, steering, and approvals."""

    def __init__(
        self,
        workspace_path: str,
        permission_callback: Optional[Callable[[Dict[str, Any]], Awaitable[bool]]] = None,
    ):
        self.workspace_path = workspace_path
        self.permission_callback = permission_callback
        self.proc_manager = AcpProcessManager(workspace_path=workspace_path, dangerously_skip_permissions=False)
        self.transport = AcpJsonRpcTransport(self.proc_manager, on_server_request=self._on_server_request)
        self.sessions = AcpSessionManager()
        self._initialized = False
        self.capabilities: Dict[str, Any] = {}

    async def _on_server_request(self, method: str, params: Dict[str, Any]) -> Dict[str, Any]:
        if method == "session/request_permission":
            approved = False
            if self.permission_callback:
                approved = await self.permission_callback(params)
            options = params.get("options") or []
            if approved:
                allow_opt = next((o for o in options if "allow" in str(o.get("kind", "")).lower()), options[0] if options else {})
                return {"outcome": {"outcome": "selected", "optionId": allow_opt.get("optionId", "allow_once")}}
            reject_opt = next((o for o in options if "reject" in str(o.get("kind", "")).lower()), None)
            if reject_opt:
                return {"outcome": {"outcome": "selected", "optionId": reject_opt.get("optionId")}}
            return {"outcome": {"outcome": "cancelled"}}
        return {}

    async def ensure_initialized(self) -> Dict[str, Any]:
        if self._initialized and self.proc_manager.is_running:
            return self.capabilities
        await self.transport.start()
        res = await self.transport.request(
            "initialize",
            {
                "protocolVersion": 1,
                "clientCapabilities": {},
                "clientInfo": {"name": "alone-digital-assistant", "version": "2.0.0"},
            },
            timeout=20.0,
        )
        self._initialized = True
        self.capabilities = res or {}
        return self.capabilities

    async def get_or_create_session(self, conversation_id: str, resume_session_id: Optional[str] = None) -> str:
        await self.ensure_initialized()
        existing = resume_session_id or self.sessions.get_session_id(conversation_id)
        if existing:
            try:
                await self.transport.request("session/load", {"sessionId": existing, "cwd": self.workspace_path, "mcpServers": []}, timeout=20.0)
                self.sessions.bind(conversation_id, existing)
                return existing
            except Exception as exc:
                logger.info(f"ACP session/load fallback to session/new for {existing}: {exc}")

        try:
            res = await self.transport.request(
                "session/new",
                {"cwd": self.workspace_path, "mcpServers": []},
                timeout=25.0,
            )
        except Exception as new_exc:
            logger.warning(f"ACP session/new failed ({new_exc}); restarting agy acp --stdio and retrying once...")
            await self.close()
            await self.ensure_initialized()
            res = await self.transport.request(
                "session/new",
                {"cwd": self.workspace_path, "mcpServers": []},
                timeout=25.0,
            )
        sid = res["sessionId"]
        self.sessions.bind(conversation_id, sid)
        return sid

    async def prompt_stream(
        self,
        *,
        conversation_id: str,
        prompt_text: str,
        resume_session_id: Optional[str] = None,
    ) -> AsyncGenerator[Dict[str, Any], None]:
        """Sends a prompt on a persistent ACP session and yields normalized ALONE events."""
        sid = await self.get_or_create_session(conversation_id, resume_session_id=resume_session_id)
        yield {"event_type": "SESSION_READY", "session_id": sid, "conversation_id": conversation_id}

        prompt_task = asyncio.create_task(
            self.transport.request(
                "session/prompt",
                {"sessionId": sid, "prompt": [{"type": "text", "text": prompt_text}]},
                timeout=300.0,
            )
        )

        while not prompt_task.done():
            try:
                notif = await asyncio.wait_for(self.transport.notifications.get(), timeout=0.25)
                mapped = self._map_notification(notif, conversation_id, sid)
                if mapped:
                    yield mapped
            except asyncio.TimeoutError:
                continue

        # Drain any remaining notifications emitted before prompt completion
        while not self.transport.notifications.empty():
            notif = self.transport.notifications.get_nowait()
            mapped = self._map_notification(notif, conversation_id, sid)
            if mapped:
                yield mapped

        result = await prompt_task
        yield {
            "event_type": "FINAL_RESPONSE",
            "session_id": sid,
            "conversation_id": conversation_id,
            "stop_reason": (result or {}).get("stopReason", "end_turn"),
            "timestamp_ms": int(time.time() * 1000),
        }

    async def cancel_turn(self, conversation_id: str) -> None:
        sid = self.sessions.get_session_id(conversation_id)
        if sid:
            await self.transport.notify("session/cancel", {"sessionId": sid})

    @staticmethod
    def _map_notification(notif: Dict[str, Any], conversation_id: str, session_id: str) -> Optional[Dict[str, Any]]:
        if notif.get("method") != "session/update":
            return None
        params = notif.get("params") or {}
        upd = params.get("update") or {}
        kind = upd.get("sessionUpdate", "")

        if kind == "agent_message_chunk":
            content = upd.get("content") or {}
            text = content.get("text", "") if isinstance(content, dict) else ""
            if text:
                return {"event_type": "ASSISTANT_CHUNK", "text_delta": text, "session_id": session_id, "conversation_id": conversation_id}
        elif kind == "tool_call":
            return {"event_type": "TOOL_CALL", "title": upd.get("title", "Tool"), "tool_call_id": upd.get("toolCallId"), "session_id": session_id}
        elif kind == "tool_call_update":
            return {"event_type": "TOOL_UPDATE", "status": upd.get("status"), "tool_call_id": upd.get("toolCallId"), "session_id": session_id}
        elif kind == "agent_thought_chunk":
            content = upd.get("content") or {}
            text = content.get("text", "") if isinstance(content, dict) else ""
            if text:
                return {"event_type": "THOUGHT_CHUNK", "text_delta": text, "session_id": session_id}
        return None

    async def close(self) -> None:
        await self.transport.close()
