"""Automated Tests for Dual-Chat Database, Linking, Sync & Runtime Modes."""

import json
import os
import sys
import time
import jwt
import pytest
from fastapi.testclient import TestClient

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
if ROOT not in sys.path:
    sys.path.insert(0, ROOT)

from api.index import app
from api.v1 import dual_chat_routes
from integrations.antigravity.conversation_gateway import DualChatConversationGateway
from security.request_signing import sign_worker_payload
from tests.test_cloud_pipeline import FakeSupabaseDB


@pytest.fixture
def dual_chat_client(monkeypatch):
    os.environ["SUPABASE_JWT_SECRET"] = "test-jwt-secret"
    os.environ["ALONE_WORKER_HMAC_SECRET"] = "test-worker-secret"
    fake_db = FakeSupabaseDB()
    fake_db.tables.update({
        "alone_chat_conversations": [],
        "alone_chat_messages": [],
        "antigravity_chat_conversations": [],
        "antigravity_chat_messages": [],
        "conversation_links": [],
        "antigravity_agent_sessions": [],
        "conversation_message_deliveries": [],
        "antigravity_agent_tasks": [],
        "antigravity_agent_events": [],
    })
    monkeypatch.setattr(dual_chat_routes, "_get_gateway", lambda: DualChatConversationGateway(fake_db))
    return TestClient(app), fake_db


def _jwt(user_id: str) -> str:
    return jwt.encode({"sub": user_id, "email": f"{user_id}@alone.ai"}, "test-jwt-secret", algorithm="HS256")


def test_dual_chat_linking_sync_idempotency_and_isolation(dual_chat_client):
    client, db = dual_chat_client
    h1 = {"Authorization": f"Bearer {_jwt('user-1')}"}
    h2 = {"Authorization": f"Bearer {_jwt('user-2')}"}

    # 1. Send message -> creates ALONE conv, Antigravity conv, link, session, delivery, task
    r1 = client.post(
        "/v1/conversations/messages",
        json={"client_message_id": "cmsg-1", "content": "Inspect Android project", "runtime_mode": "EXISTING_MAC_AGENT"},
        headers=h1,
    )
    assert r1.status_code == 200
    d1 = r1.json()
    assert d1["deduplicated"] is False
    alone_cid = d1["alone_conversation"]["id"]
    agy_cid = d1["antigravity_conversation"]["id"]
    deliv_id = d1["delivery"]["id"]
    assert len(db.tables["alone_chat_messages"]) == 1
    assert len(db.tables["antigravity_chat_messages"]) == 1
    assert len(db.tables["conversation_links"]) == 1

    # 2. Idempotency: same client_message_id does not duplicate
    r_dup = client.post(
        "/v1/conversations/messages",
        json={"alone_conversation_id": alone_cid, "client_message_id": "cmsg-1", "content": "Inspect Android project"},
        headers=h1,
    )
    assert r_dup.status_code == 200
    assert r_dup.json()["deduplicated"] is True
    assert len(db.tables["alone_chat_messages"]) == 1

    # 3. Worker records Antigravity response -> synced to BOTH antigravity_chat_messages & alone_chat_messages
    resp_body = {
        "user_id": "user-1",
        "antigravity_conversation_id": agy_cid,
        "content": "Inspected 142 Kotlin files.",
        "delivery_id": deliv_id,
    }
    raw = json.dumps(resp_body).encode("utf-8")
    ts = str(int(time.time()))
    sig = sign_worker_payload("worker_mac_alone_host", ts, raw, "test-worker-secret")
    r_w = client.post(
        "/v1/conversations/worker/responses",
        content=raw,
        headers={"Content-Type": "application/json", "X-Alone-Worker-Id": "worker_mac_alone_host", "X-Alone-Timestamp": ts, "X-Alone-Signature": sig},
    )
    assert r_w.status_code == 200
    assert len(db.tables["antigravity_chat_messages"]) == 2
    assert len(db.tables["alone_chat_messages"]) == 2

    # 4. User-1 reads synchronized history; User-2 is blocked (403)
    r_get = client.get(f"/v1/conversations/{alone_cid}/messages", headers=h1)
    assert r_get.status_code == 200
    assert len(r_get.json()["alone_messages"]) == 2
    assert len(r_get.json()["antigravity_messages"]) == 2

    assert client.get(f"/v1/conversations/{alone_cid}/messages", headers=h2).status_code == 403


def test_remote_agent_runtime_reports_honest_capability(dual_chat_client):
    client, _ = dual_chat_client
    h1 = {"Authorization": f"Bearer {_jwt('user-1')}"}
    r = client.post(
        "/v1/conversations/messages",
        json={"client_message_id": "cmsg-remote-1", "content": "Hello remote", "runtime_mode": "REMOTE_AGENT"},
        headers=h1,
    )
    assert r.status_code == 200
    data = r.json()
    assert data["runtime_capability"]["supported_headless"] is False
    assert data["runtime_capability"]["error_code"] == "REMOTE_AGENT_UNSUPPORTED_HEADLESS"
    assert data["delivery"]["delivery_status"] == "FAILED"
