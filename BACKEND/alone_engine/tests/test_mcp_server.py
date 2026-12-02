"""Automated Tests for ALONE Remote MCP Server, OAuth PKCE, 14 Tools, Bidirectional & Security."""

import base64
import hashlib
import json
import os
import sys
import jwt
import pytest
from fastapi.testclient import TestClient

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
if ROOT not in sys.path:
    sys.path.insert(0, ROOT)

from api.index import app
from mcp_server import router as mcp_router_mod
from mcp_server.auth import revoke_mcp_token
from orchestration.task_orchestrator import CloudTaskOrchestrator
from tests.test_cloud_pipeline import FakeSupabaseDB


@pytest.fixture
def mcp_client_and_db(monkeypatch):
    os.environ["SUPABASE_JWT_SECRET"] = "test-jwt-secret"
    fake_db = FakeSupabaseDB()
    fake_db.tables["profiles"] = [{"id": "user-1", "email": "user-1@alone.ai", "full_name": "ALONE User"}]
    fake_db.tables["automation_projects"] = [{"user_id": "user-1", "name": "alone-core"}]
    monkeypatch.setattr(
        mcp_router_mod,
        "_get_mcp_services",
        lambda: (fake_db, CloudTaskOrchestrator(fake_db)),
    )
    return TestClient(app), fake_db


def _jwt(user_id: str, scope: str = None) -> str:
    payload = {"sub": user_id, "email": f"{user_id}@alone.ai"}
    if scope is not None:
        payload["scope"] = scope
    return jwt.encode(payload, "test-jwt-secret", algorithm="HS256")


def test_mcp_protocol_initialize_and_tool_discovery(mcp_client_and_db):
    client, _ = mcp_client_and_db
    tok = _jwt("user-1")
    h = {"Authorization": f"Bearer {tok}"}

    r_init = client.post("/mcp", json={"jsonrpc": "2.0", "id": 1, "method": "initialize"}, headers=h)
    assert r_init.status_code == 200
    assert r_init.json()["result"]["protocolVersion"] == "2025-03-26"

    r_list = client.post("/mcp", json={"jsonrpc": "2.0", "id": 2, "method": "tools/list"}, headers=h)
    assert r_list.status_code == 200
    names = {t["name"] for t in r_list.json()["result"]["tools"]}
    expected = {
        "alone_get_profile", "alone_get_project_context", "alone_get_device_status",
        "alone_search_memory", "alone_create_task", "alone_get_task", "alone_list_tasks",
        "alone_update_task", "alone_send_message", "alone_notify_user",
        "alone_request_approval", "alone_store_artifact", "alone_get_artifact",
        "alone_report_completion",
    }
    assert expected == names


def test_oauth_pkce_flow_and_revocation(mcp_client_and_db):
    client, _ = mcp_client_and_db
    assert client.get("/.well-known/oauth-protected-resource").status_code == 200
    assert client.get("/.well-known/oauth-authorization-server").status_code == 200

    verifier = "test-pkce-verifier-1234567890"
    challenge = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode("ascii")).digest()).rstrip(b"=").decode("ascii")

    user_tok = _jwt("user-1")
    r_auth = client.post(
        "/oauth/authorize",
        data={
            "client_id": "antigravity-ide-client",
            "redirect_uri": "http://localhost:9999/cb",
            "code_challenge": challenge,
            "scope": "alone.profile.read alone.tasks.read",
        },
        headers={"Authorization": f"Bearer {user_tok}"},
    )
    assert r_auth.status_code == 200
    code = r_auth.json()["code"]

    r_tok = client.post(
        "/oauth/token",
        data={
            "grant_type": "authorization_code",
            "code": code,
            "code_verifier": verifier,
            "client_id": "antigravity-ide-client",
        },
    )
    assert r_tok.status_code == 200
    mcp_token = r_tok.json()["access_token"]

    # Token can read profile, but cannot create tasks (missing alone.tasks.write)
    r_prof = client.post(
        "/mcp",
        json={"jsonrpc": "2.0", "id": 10, "method": "tools/call", "params": {"name": "alone_get_profile", "arguments": {}}},
        headers={"Authorization": f"Bearer {mcp_token}"},
    )
    assert r_prof.status_code == 200

    r_denied = client.post(
        "/mcp",
        json={"jsonrpc": "2.0", "id": 11, "method": "tools/call", "params": {"name": "alone_create_task", "arguments": {"goal": "x"}}},
        headers={"Authorization": f"Bearer {mcp_token}"},
    )
    assert r_denied.status_code == 403

    # Revoked token is rejected
    revoke_mcp_token(mcp_token)
    r_rev = client.post(
        "/mcp",
        json={"jsonrpc": "2.0", "id": 12, "method": "tools/list"},
        headers={"Authorization": f"Bearer {mcp_token}"},
    )
    assert r_rev.status_code == 401


def test_mcp_bidirectional_task_lifecycle_and_cross_user_isolation(mcp_client_and_db):
    client, _ = mcp_client_and_db
    h1 = {"Authorization": f"Bearer {_jwt('user-1')}"}
    h2 = {"Authorization": f"Bearer {_jwt('user-2')}"}

    def call(headers, name, args):
        return client.post(
            "/mcp",
            json={"jsonrpc": "2.0", "id": 99, "method": "tools/call", "params": {"name": name, "arguments": args}},
            headers=headers,
        )

    # Create task via MCP
    r_create = call(h1, "alone_create_task", {"goal": "Audit and upgrade MCP"})
    assert r_create.status_code == 200
    tid = json.loads(r_create.json()["result"]["content"][0]["text"])["task"]["task_id"]

    # Update, message, notify, store artifact, request approval, report completion
    assert call(h1, "alone_update_task", {"task_id": tid, "message": "Step 1", "sequence_number": 1}).status_code == 200
    assert call(h1, "alone_send_message", {"task_id": tid, "message": "IDE msg", "sequence_number": 2}).status_code == 200
    assert call(h1, "alone_notify_user", {"task_id": tid, "title": "Update", "body": "Almost done"}).status_code == 200
    assert call(h1, "alone_store_artifact", {"task_id": tid, "title": "Diff", "content_summary": "+10/-2"}).status_code == 200
    assert call(h1, "alone_get_artifact", {"task_id": tid}).status_code == 200
    assert call(h1, "alone_request_approval", {"task_id": tid, "action_type": "GIT_PUSH", "description": "Push"}).status_code == 200
    r_comp = call(h1, "alone_report_completion", {"task_id": tid, "success": True, "result_summary": "Verified"})
    assert r_comp.status_code == 200
    assert json.loads(r_comp.json()["result"]["content"][0]["text"])["task"]["status"] == "COMPLETED"

    # Cross-user isolation: user-2 cannot read or modify user-1's task
    assert call(h2, "alone_get_task", {"task_id": tid}).status_code == 403
    assert call(h2, "alone_update_task", {"task_id": tid, "message": "hack"}).status_code == 403
