"""Automated Test Suite for ALONE Supabase <-> Vercel <-> Antigravity Cloud Pipeline."""

import json
import os
import sys
import time
from typing import Any, Dict, List
import jwt
import pytest
from fastapi.testclient import TestClient

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
if ROOT not in sys.path:
    sys.path.insert(0, ROOT)

from api.index import app
from api.v1 import cloud_pipeline_routes
from orchestration.task_orchestrator import CloudTaskOrchestrator
from orchestration.task_state_manager import can_transition
from integrations.antigravity.cloud_coordinator import AntigravityCloudCoordinator
from security.request_signing import sign_worker_payload
from security.policy_engine import evaluate_action_policy
from monitoring.execution_logs import redact_secrets


class FakeSupabaseDB:
    """In-memory mock of SupabaseServiceClient for deterministic unit/integration tests."""

    def __init__(self):
        self.tables: Dict[str, List[Dict[str, Any]]] = {
            "authorized_devices": [
                {"user_id": "user-1", "device_id": "dev-android-1", "authorization_status": "authorized"}
            ],
            "agent_workspaces": [
                {"user_id": "user-1", "workspace_id": "ws-alone", "is_authorized": True, "root_path": "/ALONE"}
            ],
            "agent_connections": [],
            "automation_workers": [],
            "automation_tasks": [],
            "automation_task_plans": [],
            "automation_task_events": [],
            "automation_approvals": [],
            "automation_artifacts": [],
            "automation_checkpoints": [],
            "automation_verification_reports": [],
            "delivery_outbox": [],
        }

    def _matches(self, row: Dict[str, Any], query: str) -> bool:
        if not query:
            return True
        for part in query.split("&"):
            if "=" not in part or part.startswith(("order=", "limit=")):
                continue
            col, cond = part.split("=", 1)
            if cond.startswith("eq."):
                val = cond[3:]
                if str(row.get(col)) != val and not (val == "true" and row.get(col) is True):
                    return False
            elif cond.startswith("in.(") and cond.endswith(")"):
                opts = cond[4:-1].split(",")
                if str(row.get(col)) not in opts:
                    return False
        return True

    async def select(self, table: str, query_params: str = "") -> List[Dict[str, Any]]:
        rows = [r for r in self.tables.get(table, []) if self._matches(r, query_params)]
        for part in query_params.split("&"):
            if part.startswith("limit="):
                rows = rows[: int(part.split("=", 1)[1])]
        return rows

    async def insert(self, table: str, payload: Any, upsert: bool = False) -> List[Dict[str, Any]]:
        items = payload if isinstance(payload, list) else [payload]
        tbl = self.tables.setdefault(table, [])
        # Enforce unique (task_id, sequence_number)
        if table == "automation_task_events":
            for it in items:
                seq = it.get("sequence_number")
                if seq is not None and any(
                    r["task_id"] == it["task_id"] and r.get("sequence_number") == seq for r in tbl
                ):
                    raise ValueError("Duplicate sequence_number")
        tbl.extend(items)
        return items

    async def update(self, table: str, match_query: str, payload: Dict[str, Any]) -> List[Dict[str, Any]]:
        updated = []
        for row in self.tables.get(table, []):
            if self._matches(row, match_query):
                row.update(payload)
                updated.append(row)
        return updated


@pytest.fixture
def client_and_db(monkeypatch):
    os.environ["SUPABASE_JWT_SECRET"] = "test-jwt-secret"
    os.environ["ALONE_WORKER_HMAC_SECRET"] = "test-worker-secret"
    fake_db = FakeSupabaseDB()
    monkeypatch.setattr(
        cloud_pipeline_routes,
        "_get_services",
        lambda: (fake_db, CloudTaskOrchestrator(fake_db), AntigravityCloudCoordinator(fake_db)),
    )
    return TestClient(app), fake_db


def _make_jwt(user_id: str) -> str:
    return jwt.encode({"sub": user_id, "email": f"{user_id}@alone.ai"}, "test-jwt-secret", algorithm="HS256")


def _post_worker(client: TestClient, path: str, body: dict):
    raw = json.dumps(body).encode("utf-8")
    ts = str(int(time.time()))
    sig = sign_worker_payload("worker_mac_alone_host", ts, raw, "test-worker-secret")
    return client.post(
        path,
        content=raw,
        headers={
            "Content-Type": "application/json",
            "X-Alone-Worker-Id": "worker_mac_alone_host",
            "X-Alone-Timestamp": ts,
            "X-Alone-Signature": sig,
        },
    )


# A. Authentication & Authorization
def test_auth_valid_invalid_and_unauthorized_device(client_and_db):
    client, _ = client_and_db
    # Missing/invalid JWT
    r = client.post("/v1/cloud/tasks", json={"goal": "test"})
    assert r.status_code == 401
    r_bad = client.post("/v1/cloud/tasks", json={"goal": "test"}, headers={"Authorization": "Bearer bad.token"})
    assert r_bad.status_code == 401
    # Unauthorized device
    tok = _make_jwt("user-1")
    r_dev = client.post(
        "/v1/cloud/tasks",
        json={"goal": "test", "device_id": "rogue-device"},
        headers={"Authorization": f"Bearer {tok}"},
    )
    assert r_dev.status_code == 403
    # Unauthorized workspace
    r_ws = client.post(
        "/v1/cloud/tasks",
        json={"goal": "test", "device_id": "dev-android-1", "workspace_id": "forbidden-ws"},
        headers={"Authorization": f"Bearer {tok}"},
    )
    assert r_ws.status_code == 403


# B. Command Delivery & Idempotency
def test_idempotent_task_creation_and_worker_claim(client_and_db):
    client, _ = client_and_db
    tok = _make_jwt("user-1")
    headers = {"Authorization": f"Bearer {tok}"}
    payload = {"goal": "Run pytest", "device_id": "dev-android-1", "workspace_id": "ws-alone", "idempotency_key": "idem-1"}

    r1 = client.post("/v1/cloud/tasks", json=payload, headers=headers)
    assert r1.status_code == 200
    tid1 = r1.json()["task"]["task_id"]
    assert r1.json()["deduplicated"] is False

    # Duplicate command with same idempotency_key returns same task
    r2 = client.post("/v1/cloud/tasks", json=payload, headers=headers)
    assert r2.status_code == 200
    assert r2.json()["deduplicated"] is True
    assert r2.json()["task"]["task_id"] == tid1

    # Worker claims task
    claim_body = {"worker_id": "worker_mac_alone_host", "connection_id": "conn_1"}
    r_claim = _post_worker(client, "/v1/cloud/worker/claim", claim_body)
    assert r_claim.status_code == 200
    assert r_claim.json()["task"]["task_id"] == tid1
    assert r_claim.json()["task"]["status"] == "DISPATCHING"


# C. Event Handling, Deduplication & HMAC Verification
def test_event_sequencing_and_invalid_signature(client_and_db):
    client, _ = client_and_db
    tok = _make_jwt("user-1")
    r = client.post("/v1/cloud/tasks", json={"goal": "Build APK"}, headers={"Authorization": f"Bearer {tok}"})
    tid = r.json()["task"]["task_id"]

    # Invalid HMAC signature rejected
    bad_ev = {"task_id": tid, "events": [{"sequence_number": 1, "event_type": "STEP", "message": "hi"}]}
    r_sig = client.post(
        "/v1/cloud/worker/events",
        json=bad_ev,
        headers={"X-Alone-Worker-Id": "w1", "X-Alone-Timestamp": str(int(time.time())), "X-Alone-Signature": "deadbeef"},
    )
    assert r_sig.status_code == 401

    # Valid sequenced events + duplicate seq 1 ignored
    ev_body = {
        "task_id": tid,
        "events": [
            {"sequence_number": 1, "event_type": "TASK_ACCEPTED", "message": "Claimed"},
            {"sequence_number": 2, "event_type": "STEP_UPDATE", "message": "Compiling"},
        ],
    }
    r_ev = _post_worker(client, "/v1/cloud/worker/events", ev_body)
    assert r_ev.status_code == 200
    assert r_ev.json()["inserted"] == 2

    # Replay seq 1 -> inserted == 0
    r_dup = _post_worker(client, "/v1/cloud/worker/events", ev_body)
    assert r_dup.status_code == 200
    assert r_dup.json()["inserted"] == 0


# D. Recovery & Catch-up Sync
def test_reconnect_catchup_and_checkpoint(client_and_db):
    client, _ = client_and_db
    tok = _make_jwt("user-1")
    r = client.post("/v1/cloud/tasks", json={"goal": "Check git"}, headers={"Authorization": f"Bearer {tok}"})
    tid = r.json()["task"]["task_id"]

    ev_body = {
        "task_id": tid,
        "events": [
            {"sequence_number": 1, "event_type": "TASK_ACCEPTED", "message": "S1"},
            {"sequence_number": 2, "event_type": "STEP_UPDATE", "message": "S2"},
        ],
    }
    _post_worker(client, "/v1/cloud/worker/events", ev_body)

    chk_body = {"task_id": tid, "sequence_number": 2, "stage": "RUNNING", "state_snapshot": {"step": 2}}
    r_chk = _post_worker(client, "/v1/cloud/worker/checkpoints", chk_body)
    assert r_chk.status_code == 200

    # Catch-up after seq=1 only returns seq=2
    r_get = client.get(f"/v1/cloud/tasks/{tid}?after_seq=1", headers={"Authorization": f"Bearer {tok}"})
    assert r_get.status_code == 200
    assert len(r_get.json()["events"]) == 1
    assert r_get.json()["events"][0]["sequence_number"] == 2


# E. Verification Gating
def test_verification_gates_completion(client_and_db):
    client, _ = client_and_db
    tok = _make_jwt("user-1")
    r = client.post("/v1/cloud/tasks", json={"goal": "Deploy"}, headers={"Authorization": f"Bearer {tok}"})
    tid = r.json()["task"]["task_id"]

    # Worker claims success=True, but verification.passed=False -> must transition to FAILED
    comp_body = {
        "task_id": tid,
        "success": True,
        "result_summary": "Done",
        "verification": {"passed": False, "build_passed": False},
    }
    r_comp = _post_worker(client, "/v1/cloud/worker/complete", comp_body)
    assert r_comp.status_code == 200
    assert r_comp.json()["task"]["status"] == "FAILED"


# F. Security: Cross-User Isolation, Approval Policy & Secret Redaction
def test_cross_user_isolation_approvals_and_redaction(client_and_db):
    client, _ = client_and_db
    tok1 = _make_jwt("user-1")
    tok2 = _make_jwt("user-2")

    r = client.post("/v1/cloud/tasks", json={"goal": "git push origin main"}, headers={"Authorization": f"Bearer {tok1}"})
    tid = r.json()["task"]["task_id"]

    # User 2 cannot read or cancel User 1's task
    assert client.get(f"/v1/cloud/tasks/{tid}", headers={"Authorization": f"Bearer {tok2}"}).status_code == 403
    assert client.post(f"/v1/cloud/tasks/{tid}/cancel", headers={"Authorization": f"Bearer {tok2}"}).status_code == 403

    # Policy engine flags destructive operations
    req_apr, rule = evaluate_action_policy("TASK_GOAL", "rm -rf /tmp/test")
    assert req_apr is True and "DELETE_FILE" in rule

    # Approval workflow scoped to user-1
    apr_body = {"task_id": tid, "action_type": "GIT_PUSH", "description": "Push to main"}
    r_apr = _post_worker(client, "/v1/cloud/worker/approvals", apr_body)
    apr_id = r_apr.json()["approval"]["approval_id"]

    assert client.post(
        f"/v1/cloud/tasks/{tid}/approvals/{apr_id}",
        json={"approved": True},
        headers={"Authorization": f"Bearer {tok2}"},
    ).status_code == 403

    r_ok = client.post(
        f"/v1/cloud/tasks/{tid}/approvals/{apr_id}",
        json={"approved": True},
        headers={"Authorization": f"Bearer {tok1}"},
    )
    assert r_ok.status_code == 200
    assert r_ok.json()["task_status"] == "RUNNING"

    # Secret redaction & state machine sanity
    assert "[REDACTED_SECRET]" in redact_secrets("token=eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.abc")
    assert can_transition("QUEUED", "DISPATCHING") is True
    assert can_transition("COMPLETED", "RUNNING") is False
