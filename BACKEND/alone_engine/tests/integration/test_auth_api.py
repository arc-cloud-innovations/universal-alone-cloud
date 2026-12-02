import time
import base64
import hmac
import hashlib
import pytest
from fastapi.testclient import TestClient
from server import app

client = TestClient(app)


def test_device_enrollment_and_token_flow():
    # 1. Enroll device
    enroll_resp = client.post("/api/v1/auth/enroll", json={
        "device_id": "pixel-8-pro-test",
        "device_name": "Google Pixel 8 Pro",
        "public_key_b64": "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8A"
    })
    assert enroll_resp.status_code == 200
    enroll_data = enroll_resp.json()
    assert enroll_data["status"] == "ENROLLED"
    client_secret = enroll_data["client_secret"]
    assert len(client_secret) == 64

    # 2. Acquire JWT token
    token_resp = client.post("/api/v1/auth/token", json={
        "device_id": "pixel-8-pro-test",
        "client_secret": client_secret
    })
    assert token_resp.status_code == 200
    token_data = token_resp.json()
    token = token_data["access_token"]
    assert token.count(".") == 2

    # 3. Verify JWT token
    verify_resp = client.get("/api/v1/auth/verify", headers={
        "Authorization": f"Bearer {token}"
    })
    assert verify_resp.status_code == 200
    claims = verify_resp.json()["claims"]
    assert claims["sub"] == "pixel-8-pro-test"
    assert claims["device_name"] == "Google Pixel 8 Pro"


def test_secure_command_verification_endpoint():
    # Enrolling device
    enroll_resp = client.post("/api/v1/auth/enroll", json={
        "device_id": "galaxy-s24-test",
        "device_name": "Samsung Galaxy S24 Ultra"
    })
    secret = enroll_resp.json()["client_secret"]

    # Construct signed request
    command_text = "open YouTube"
    now_ms = int(time.time() * 1000)
    nonce = f"nonce-{now_ms}"
    canonical = f"{now_ms}:{nonce}:{command_text}"
    sig_bytes = hmac.new(secret.encode("utf-8"), canonical.encode("utf-8"), hashlib.sha256).digest()
    sig_b64 = base64.b64encode(sig_bytes).decode("utf-8")

    # Call endpoint with valid signature
    cmd_resp = client.post(
        "/api/v1/auth/verify-command",
        json={
            "command": command_text,
            "device_id": "galaxy-s24-test"
        },
        headers={
            "x-alone-timestamp": str(now_ms),
            "x-alone-nonce": nonce,
            "x-alone-signature": sig_b64
        }
    )
    assert cmd_resp.status_code == 200
    assert cmd_resp.json()["status"] == "ACCEPTED"
    assert cmd_resp.json()["verified"] is True

    # Call endpoint again with identical nonce -> must be rejected (replay attack prevention)
    replay_resp = client.post(
        "/api/v1/auth/verify-command",
        json={
            "command": command_text,
            "device_id": "galaxy-s24-test"
        },
        headers={
            "x-alone-timestamp": str(now_ms),
            "x-alone-nonce": nonce,
            "x-alone-signature": sig_b64
        }
    )
    assert replay_resp.status_code == 403
    assert "Replay attack detected" in replay_resp.json()["detail"]
