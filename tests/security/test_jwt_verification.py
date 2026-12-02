"""
Security Test Suite: Supabase Cryptographic JWT Verification.
Tests valid, expired, forged, malformed, tampered, and algorithm-restricted tokens.
"""

import time
import pytest
import jwt
from cryptography.hazmat.primitives.asymmetric import rsa

import sys
from pathlib import Path
_engine_path = Path(__file__).resolve().parent.parent.parent / "BACKEND" / "alone_engine"
if str(_engine_path) not in sys.path:
    sys.path.insert(0, str(_engine_path))

from security.jwt_verifier import SupabaseJWTVerifier
from security.token_validation import (
    InvalidTokenError,
    ExpiredTokenError,
    UntrustedIssuerError,
    InvalidAudienceError,
)
from security.security_config import security_settings


@pytest.fixture
def test_rsa_keypair():
    private_key = rsa.generate_private_key(
        public_exponent=65537,
        key_size=2048,
    )
    return private_key


def test_malformed_tokens():
    """Verify that malformed tokens with invalid segment counts are rejected."""
    with pytest.raises(InvalidTokenError):
        SupabaseJWTVerifier.verify_token("")

    with pytest.raises(InvalidTokenError):
        SupabaseJWTVerifier.verify_token("not-a-token")

    with pytest.raises(InvalidTokenError):
        SupabaseJWTVerifier.verify_token("part1.part2")  # Missing signature

    with pytest.raises(InvalidTokenError):
        SupabaseJWTVerifier.verify_token("a.b.c.d")  # Too many segments


def test_algorithm_none_attack_rejected():
    """Verify that 'none' algorithm tokens (CVE-2015-9235 style attacks) are strictly rejected."""
    none_token = jwt.encode(
        {"sub": "attacker-user-id", "exp": time.time() + 3600, "aud": "authenticated"},
        key="",
        algorithm="none"
    )
    with pytest.raises(InvalidTokenError):
        SupabaseJWTVerifier.verify_token(none_token)


def test_unsupported_algorithm_rejected():
    """Verify that tokens using algorithms outside of allowed set are rejected."""
    unsupported_token = jwt.encode(
        {"sub": "attacker-user-id", "exp": time.time() + 3600, "aud": "authenticated"},
        key="test-key-of-sufficient-length-for-hmac-sha512-testing-purposes-1234567890",
        algorithm="HS512"
    )
    with pytest.raises(InvalidTokenError):
        SupabaseJWTVerifier.verify_token(unsupported_token)


def test_expired_token_rejection():
    """Verify that tokens with past expiration dates are strictly rejected."""
    test_secret = "test-secret-key-12345678901234567890"
    security_settings.supabase_jwt_secret = test_secret
    
    expired_payload = {
        "sub": "user-123",
        "email": "test@alone.ai",
        "role": "authenticated",
        "aud": "authenticated",
        "iss": security_settings.expected_issuer,
        "exp": time.time() - 3600,  # 1 hour in the past
        "iat": time.time() - 7200,
    }
    expired_token = jwt.encode(expired_payload, test_secret, algorithm="HS256")

    with pytest.raises(ExpiredTokenError):
        SupabaseJWTVerifier.verify_token(expired_token)


def test_forged_signature_rejection(test_rsa_keypair):
    """Verify that forged tokens signed with an unauthorized key are rejected."""
    forged_payload = {
        "sub": "00000000-0000-0000-0000-000000000000",
        "email": "admin@alone.ai",
        "role": "authenticated",
        "aud": "authenticated",
        "iss": security_settings.expected_issuer,
        "exp": time.time() + 3600,
    }
    forged_token = jwt.encode(forged_payload, test_rsa_keypair, algorithm="RS256")

    with pytest.raises(InvalidTokenError):
        SupabaseJWTVerifier.verify_token(forged_token)


def test_tampered_payload_rejection():
    """Verify that modifying the payload of a signed token breaks verification."""
    test_secret = "test-secret-key-12345678901234567890"
    security_settings.supabase_jwt_secret = test_secret

    valid_payload = {
        "sub": "victim-user-id",
        "email": "victim@alone.ai",
        "role": "authenticated",
        "aud": "authenticated",
        "iss": security_settings.expected_issuer,
        "exp": time.time() + 3600,
    }
    valid_token = jwt.encode(valid_payload, test_secret, algorithm="HS256")

    parts = valid_token.split(".")
    tampered_payload_segment = parts[1][:-2] + ("AA" if parts[1][-2:] != "AA" else "BB")
    tampered_token = f"{parts[0]}.{tampered_payload_segment}.{parts[2]}"

    with pytest.raises(InvalidTokenError):
        SupabaseJWTVerifier.verify_token(tampered_token)


def test_invalid_audience_rejection():
    """Verify that tokens intended for other services are rejected."""
    test_secret = "test-secret-key-12345678901234567890"
    security_settings.supabase_jwt_secret = test_secret

    wrong_aud_payload = {
        "sub": "user-456",
        "email": "user@alone.ai",
        "role": "authenticated",
        "aud": "other-service-audience",
        "iss": security_settings.expected_issuer,
        "exp": time.time() + 3600,
    }
    wrong_aud_token = jwt.encode(wrong_aud_payload, test_secret, algorithm="HS256")

    with pytest.raises(InvalidTokenError):
        SupabaseJWTVerifier.verify_token(wrong_aud_token)


def test_valid_token_acceptance():
    """Verify that properly signed, active tokens return verified user details."""
    test_secret = "test-secret-key-12345678901234567890"
    security_settings.supabase_jwt_secret = test_secret

    legit_payload = {
        "sub": "4039c8a9-bbdb-4192-99fd-11b7854cac93",
        "email": "shaiksaidulu2025@alone.ai",
        "role": "authenticated",
        "aud": "authenticated",
        "iss": security_settings.expected_issuer,
        "exp": time.time() + 3600,
        "user_metadata": {
            "tier": "pro",
            "full_name": "ARC Admin"
        }
    }
    legit_token = jwt.encode(legit_payload, test_secret, algorithm="HS256")

    user = SupabaseJWTVerifier.verify_token(legit_token)
    assert user["authenticated"] is True
    assert user["user_id"] == "4039c8a9-bbdb-4192-99fd-11b7854cac93"
    assert user["email"] == "shaiksaidulu2025@alone.ai"
    assert user["tier"] == "pro"
    assert user["metadata"]["full_name"] == "ARC Admin"
