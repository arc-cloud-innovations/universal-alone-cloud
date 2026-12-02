import time
import pytest
from app.security.crypto_verifier import CryptographicVerifier
from app.security.jwt_auth import JWTAuthManager


def test_hmac_signature_verification_success():
    verifier = CryptographicVerifier(secret_key="my-super-secret-key-32b", max_skew_seconds=10)
    payload = '{"command": "open YouTube"}'
    now_ms = int(time.time() * 1000)
    nonce = "unique-nonce-001"

    # Compute valid signature
    import hmac
    import hashlib
    import base64
    canonical = f"{now_ms}:{nonce}:{payload}"
    sig_bytes = hmac.new(b"my-super-secret-key-32b", canonical.encode("utf-8"), hashlib.sha256).digest()
    sig_b64 = base64.b64encode(sig_bytes).decode("utf-8")

    is_valid, reason = verifier.verify_request(
        payload=payload,
        timestamp_ms=now_ms,
        nonce=nonce,
        signature_b64=sig_b64
    )
    assert is_valid is True
    assert "verified successfully" in reason


def test_hmac_replay_attack_prevention():
    verifier = CryptographicVerifier(secret_key="my-super-secret-key-32b", max_skew_seconds=10)
    payload = '{"command": "open YouTube"}'
    now_ms = int(time.time() * 1000)
    nonce = "replay-nonce-999"

    import hmac
    import hashlib
    import base64
    canonical = f"{now_ms}:{nonce}:{payload}"
    sig_bytes = hmac.new(b"my-super-secret-key-32b", canonical.encode("utf-8"), hashlib.sha256).digest()
    sig_b64 = base64.b64encode(sig_bytes).decode("utf-8")

    # First consumption succeeds
    valid_1, _ = verifier.verify_request(payload, now_ms, nonce, sig_b64)
    assert valid_1 is True

    # Immediate replay with identical nonce must be rejected
    valid_2, reason_2 = verifier.verify_request(payload, now_ms, nonce, sig_b64)
    assert valid_2 is False
    assert "Replay attack detected" in reason_2


def test_hmac_timestamp_skew_rejection():
    verifier = CryptographicVerifier(secret_key="my-super-secret-key-32b", max_skew_seconds=5)
    payload = '{"command": "open YouTube"}'
    stale_ms = int((time.time() - 30) * 1000)  # 30 seconds ago
    nonce = "stale-nonce-123"

    import hmac
    import hashlib
    import base64
    canonical = f"{stale_ms}:{nonce}:{payload}"
    sig_bytes = hmac.new(b"my-super-secret-key-32b", canonical.encode("utf-8"), hashlib.sha256).digest()
    sig_b64 = base64.b64encode(sig_bytes).decode("utf-8")

    is_valid, reason = verifier.verify_request(payload, stale_ms, nonce, sig_b64)
    assert is_valid is False
    assert "Request expired" in reason


def test_jwt_issuance_and_decoding():
    jwt = JWTAuthManager(secret_key="test-jwt-secret-key-production-32b", default_expiry_seconds=60)

    token = jwt.create_token(subject="device-android-01", scopes=["device:command", "device:read"])
    assert token.count(".") == 2

    is_valid, payload, reason = jwt.decode_and_verify(token)
    assert is_valid is True
    assert payload is not None
    assert payload["sub"] == "device-android-01"
    assert "device:command" in payload["scopes"]


def test_jwt_expired_token_rejection():
    jwt = JWTAuthManager(secret_key="test-jwt-secret-key-production-32b")

    # Create token that expired 10 seconds ago
    token = jwt.create_token(subject="device-android-01", expires_in=-10)

    is_valid, payload, reason = jwt.decode_and_verify(token)
    assert is_valid is False
    assert payload is None
    assert "Token expired" in reason
