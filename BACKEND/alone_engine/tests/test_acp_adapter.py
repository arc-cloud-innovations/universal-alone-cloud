"""Automated Tests for Antigravity ACP Client Adapter & Session Continuity."""

import asyncio
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
if ROOT not in sys.path:
    sys.path.insert(0, ROOT)

from automation.mac_bridge.acp.acp_client import AcpSessionManager, AntigravityAcpClient


def test_acp_session_mapping_and_notification_normalization():
    mgr = AcpSessionManager()
    assert mgr.get_session_id("conv-1") is None
    mgr.bind("conv-1", "sess-acp-123")
    assert mgr.get_session_id("conv-1") == "sess-acp-123"
    mgr.unbind("conv-1")
    assert mgr.get_session_id("conv-1") is None

    chunk = AntigravityAcpClient._map_notification(
        {"method": "session/update", "params": {"update": {"sessionUpdate": "agent_message_chunk", "content": {"text": "Hello"}}}},
        "conv-1",
        "sess-1",
    )
    assert chunk == {"event_type": "ASSISTANT_CHUNK", "text_delta": "Hello", "session_id": "sess-1", "conversation_id": "conv-1"}

    tool = AntigravityAcpClient._map_notification(
        {"method": "session/update", "params": {"update": {"sessionUpdate": "tool_call", "title": "Read file", "toolCallId": "tc-1"}}},
        "conv-1",
        "sess-1",
    )
    assert tool["event_type"] == "TOOL_CALL"
    assert tool["title"] == "Read file"


def test_acp_permission_callback_allow_and_deny():
    async def run():
        async def allow_cb(_params):
            return True

        async def deny_cb(_params):
            return False

        c_allow = AntigravityAcpClient("/tmp", permission_callback=allow_cb)
        res_allow = await c_allow._on_server_request(
            "session/request_permission",
            {"options": [{"kind": "allow_once", "optionId": "opt-allow"}, {"kind": "reject_once", "optionId": "opt-deny"}]},
        )
        assert res_allow["outcome"]["optionId"] == "opt-allow"

        c_deny = AntigravityAcpClient("/tmp", permission_callback=deny_cb)
        res_deny = await c_deny._on_server_request(
            "session/request_permission",
            {"options": [{"kind": "allow_once", "optionId": "opt-allow"}, {"kind": "reject_once", "optionId": "opt-deny"}]},
        )
        assert res_deny["outcome"]["optionId"] == "opt-deny"

    asyncio.run(run())
