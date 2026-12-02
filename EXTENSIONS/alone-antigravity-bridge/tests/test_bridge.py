"""Automated test suite covering all 18 ALONE Antigravity Bridge scenarios."""

import json
import sys
import time
import unittest
from pathlib import Path

BRIDGE_ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(BRIDGE_ROOT))

from mcp.server import AloneBridgeMCPServer  # noqa: E402
from src.authentication.auth_manager import AuthenticationManager  # noqa: E402
from src.core.bridge_core import AloneAntigravityBridgeCore  # noqa: E402
from src.diagnostics.logger import ConnectionStatus, redact_secrets  # noqa: E402
from src.events.event_manager import ExecutionEvent  # noqa: E402
from src.repositories.repo_context_manager import RepositoryContextManager  # noqa: E402
from src.security.permission_manager import PermissionTier  # noqa: E402
from src.tasks.task_manager import BridgeTask, TaskLifecycleState  # noqa: E402


class TestAloneAntigravityBridge(unittest.TestCase):
    def setUp(self) -> None:
        self.core = AloneAntigravityBridgeCore(
            env_name="production",
            allowed_repositories=["arc-cloud-innovations/universal-alone-cloud"],
            shared_secret="test_hmac_secret_123",
        )

    def test_01_manifest_and_activation(self) -> None:
        manifest = json.loads((BRIDGE_ROOT / "plugin.json").read_text())
        self.assertEqual(manifest["name"], "alone-antigravity-bridge")
        self.assertEqual(manifest["author"]["name"], "Universal Cloud Innovations Private Limited")
        self.assertTrue((BRIDGE_ROOT / "mcp_config.json").is_file())
        self.assertTrue((BRIDGE_ROOT / "hooks.json").is_file())

    def test_02_backend_environments_and_diagnostics(self) -> None:
        self.assertEqual(self.core.connection.backend_url, "https://aloneengine.vercel.app")
        diag = self.core.diagnostics_report()
        self.assertEqual(diag["connection_status"], ConnectionStatus.DISCONNECTED.value)

    def test_03_auth_signing_and_invalid_rejection(self) -> None:
        body = b'{"task_id":"t1"}'
        headers = self.core.auth.sign_request(body)
        self.assertTrue(
            self.core.auth.verify_request(
                headers["X-Alone-Worker-Id"],
                headers["X-Alone-Timestamp"],
                headers["X-Alone-Signature"],
                body,
            )
        )
        # Replay rejection
        self.assertFalse(
            self.core.auth.verify_request(
                headers["X-Alone-Worker-Id"],
                headers["X-Alone-Timestamp"],
                headers["X-Alone-Signature"],
                body,
            )
        )
        # Invalid signature rejection
        self.assertFalse(self.core.auth.verify_request("worker", str(int(time.time())), "bad_sig", body))

    def test_04_expired_credential_and_rotation(self) -> None:
        cred = self.core.auth.issue_short_lived_credential(ttl_s=1)
        self.assertTrue(cred.is_expired(now=cred.issued_at + 5))
        rotated = self.core.auth.rotate_credential(ttl_s=900)
        self.assertNotEqual(cred.token, rotated.token)
        self.assertFalse(rotated.is_expired())

    def test_05_mcp_connectivity_and_tools(self) -> None:
        srv = AloneBridgeMCPServer()
        init = srv.handle_request({"jsonrpc": "2.0", "id": 1, "method": "initialize"})
        self.assertEqual(init["result"]["serverInfo"]["name"], "alone-bridge-mcp")
        tools = srv.handle_request({"jsonrpc": "2.0", "id": 2, "method": "tools/list"})
        self.assertEqual(len(tools["result"]["tools"]), 8)

    def test_06_task_delivery_and_duplicate_prevention(self) -> None:
        t1 = BridgeTask(
            task_id="t_100",
            user_id="u_1",
            alone_conversation_id="conv_1",
            repository_name="arc-cloud-innovations/universal-alone-cloud",
            branch_name="main",
            description="Analyze README.md",
            idempotency_key="idem_unique_100",
        )
        res1 = self.core.receive_task(t1)
        self.assertEqual(res1.state, TaskLifecycleState.DISPATCHING)
        t_dup = BridgeTask(
            task_id="t_100_dup",
            user_id="u_1",
            alone_conversation_id="conv_1",
            repository_name="arc-cloud-innovations/universal-alone-cloud",
            branch_name="main",
            description="Analyze README.md",
            idempotency_key="idem_unique_100",
        )
        res_dup = self.core.receive_task(t_dup)
        self.assertEqual(res_dup.task_id, "t_100")

    def test_07_follow_up_and_session_continuation_and_cross_user(self) -> None:
        t = BridgeTask(
            task_id="t_200",
            user_id="u_1",
            alone_conversation_id="conv_2",
            repository_name="arc-cloud-innovations/universal-alone-cloud",
            branch_name="main",
            description="Create feature branch",
        )
        res = self.core.receive_task(t)
        resumed = self.core.sessions.create_or_resume("u_1", "conv_2", "arc-cloud-innovations/universal-alone-cloud", res.antigravity_session_id)
        self.assertEqual(resumed.session_id, res.antigravity_session_id)
        with self.assertRaises(PermissionError):
            self.core.sessions.get_session(res.antigravity_session_id, "u_2")

    def test_08_repository_authorization_and_sanitization(self) -> None:
        unauth = BridgeTask(
            task_id="t_unauth",
            user_id="u_1",
            alone_conversation_id="conv_3",
            repository_name="other-org/secret-repo",
            branch_name="main",
            description="Read files",
        )
        with self.assertRaises(PermissionError):
            self.core.receive_task(unauth)
        clean = RepositoryContextManager.sanitize_context_payload({"repo": "uac", "access_token": "gho_secret12345"})
        self.assertNotIn("access_token", clean)
        self.assertEqual(redact_secrets("token=ghp_abcdefghij12345"), "token=[REDACTED]")

    def test_09_sensitive_operation_approval_and_cancellation(self) -> None:
        tier, req = self.core.security.classify_operation("delete repository universal-alone-cloud")
        self.assertEqual(tier, PermissionTier.CRITICAL)
        self.assertTrue(req)

        t = BridgeTask(
            task_id="t_crit",
            user_id="u_1",
            alone_conversation_id="conv_4",
            repository_name="arc-cloud-innovations/universal-alone-cloud",
            branch_name="main",
            description="delete repository universal-alone-cloud",
        )
        res = self.core.receive_task(t)
        self.assertEqual(res.state, TaskLifecycleState.WAITING_FOR_APPROVAL)
        with self.assertRaises(PermissionError):
            self.core.approve_task("t_crit", "u_2", True)
        approved = self.core.approve_task("t_crit", "u_1", True)
        self.assertEqual(approved.state, TaskLifecycleState.DISPATCHING)

        cancelled = self.core.tasks.cancel_task("t_crit", "u_1")
        self.assertEqual(cancelled.state, TaskLifecycleState.CANCELLED)

    def test_10_event_sync_and_dual_chat_separation(self) -> None:
        ev = ExecutionEvent("ev_1", "t_ev", 1, "AGENT_RESPONSE", "Done")
        self.assertTrue(self.core.publish_event(ev))
        self.assertFalse(self.core.publish_event(ev))  # deduplicated
        agy_conv = self.core.conversations.get_linked_antigravity_conv("conv_dual")
        self.core.conversations.record_alone_message("conv_dual", "user", "hi", "t_ev", "k1")
        self.core.conversations.record_antigravity_message(agy_conv, "assistant", "hello", "t_ev", "k2")
        self.assertEqual(len(self.core.conversations.get_alone_history("conv_dual")), 1)
        self.assertEqual(len(self.core.conversations.get_antigravity_history(agy_conv)), 1)

    def test_11_jwt_and_hmac_headers_and_latest_task_fallback(self) -> None:
        self.core.connection.user_token = "jwt_test_token"
        headers = self.core.connection._auth_headers(b"{}")
        self.assertIn("X-Alone-Signature", headers)
        self.assertEqual(headers["Authorization"], "Bearer jwt_test_token")

        srv = AloneBridgeMCPServer()
        latest = srv.handle_request({"jsonrpc": "2.0", "id": 3, "method": "tools/call", "params": {"name": "alone_get_task", "arguments": {"task_id": "latest"}}})
        body = json.loads(latest["result"]["content"][0]["text"])
        self.assertIn("error", body)


if __name__ == "__main__":
    unittest.main()
