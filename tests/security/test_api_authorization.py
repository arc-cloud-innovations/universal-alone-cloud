"""
Security Test Suite: Backend API Authorization & 401 Enforcement.
Verifies FastAPI endpoints strictly reject unauthorized requests with HTTP 401.
"""

import time
import pytest
import jwt
from fastapi.testclient import TestClient

import sys
from pathlib import Path
_engine_path = Path(__file__).resolve().parent.parent.parent / "BACKEND" / "alone_engine"
if str(_engine_path) not in sys.path:
    sys.path.insert(0, str(_engine_path))

from api.index import app
from security.security_config import security_settings

client = TestClient(app)
TEST_SECRET = "test-secret-key-12345678901234567890"


@pytest.fixture(autouse=True)
def setup_secret():
    security_settings.supabase_jwt_secret = TEST_SECRET
    yield
    security_settings.supabase_jwt_secret = None


def create_token(payload: dict) -> str:
    return jwt.encode(payload, TEST_SECRET, algorithm="HS256")


def test_health_endpoint_unauthenticated():
    """Verify health endpoint indicates unauthenticated when no token is supplied."""
    response = client.get("/health")
    assert response.status_code == 200
    data = response.json()
    assert data["authenticated"] is False
    assert data["user_id"] is None


def test_health_endpoint_invalid_token():
    """Verify health endpoint rejects invalid token with HTTP 401."""
    response = client.get("/health", headers={"Authorization": "Bearer completely-bogus-token"})
    assert response.status_code == 401


def test_health_endpoint_expired_token():
    """Verify health endpoint rejects expired token with HTTP 401."""
    expired_token = create_token({
        "sub": "user-expired",
        "email": "expired@alone.ai",
        "role": "authenticated",
        "aud": "authenticated",
        "iss": security_settings.expected_issuer,
        "exp": time.time() - 3600,
    })
    response = client.get("/health", headers={"Authorization": f"Bearer {expired_token}"})
    assert response.status_code == 401


def test_health_endpoint_valid_token():
    """Verify health endpoint correctly binds authenticated user ID from valid token."""
    valid_token = create_token({
        "sub": "test-uuid-112233",
        "email": "user@alone.ai",
        "role": "authenticated",
        "aud": "authenticated",
        "iss": security_settings.expected_issuer,
        "exp": time.time() + 3600,
    })
    response = client.get("/health", headers={"Authorization": f"Bearer {valid_token}"})
    assert response.status_code == 200
    data = response.json()
    assert data["authenticated"] is True
    assert data["user_id"] == "test-uuid-112233"

