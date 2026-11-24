"""
ALONE — JWT Authentication & Bearer Token Management
Zero-dependency lightweight JWT encoder & decoder with HS256 algorithm.
"""

import json
import time
import hmac
import hashlib
import base64
from typing import Dict, Any, Optional, Tuple


def _b64url_encode(data: bytes) -> str:
    return base64.urlsafe_b64encode(data).decode("utf-8").rstrip("=")


def _b64url_decode(data: str) -> bytes:
    padding = 4 - (len(data) % 4)
    if padding < 4:
        data += "=" * padding
    return base64.urlsafe_b64decode(data)


class JWTAuthManager:
    """Provides secure JSON Web Token generation, decoding, and expiration enforcement."""

    def __init__(self, secret_key: str = "alone-jwt-super-secret-key-production-32b", default_expiry_seconds: int = 3600):
        self.secret_key = secret_key
        self.default_expiry_seconds = default_expiry_seconds

    def create_token(self, subject: str, scopes: Optional[list] = None, custom_claims: Optional[Dict[str, Any]] = None, expires_in: Optional[int] = None) -> str:
        header = {"alg": "HS256", "typ": "JWT"}
        now = int(time.time())
        exp = now + (expires_in or self.default_expiry_seconds)

        payload: Dict[str, Any] = {
            "sub": subject,
            "iat": now,
            "exp": exp,
            "scopes": scopes or ["assistant:read", "assistant:execute"]
        }
        if custom_claims:
            payload.update(custom_claims)

        hdr_b64 = _b64url_encode(json.dumps(header, separators=(",", ":")).encode("utf-8"))
        pay_b64 = _b64url_encode(json.dumps(payload, separators=(",", ":")).encode("utf-8"))

        signing_input = f"{hdr_b64}.{pay_b64}"
        sig = hmac.new(self.secret_key.encode("utf-8"), signing_input.encode("utf-8"), hashlib.sha256).digest()
        sig_b64 = _b64url_encode(sig)

        return f"{signing_input}.{sig_b64}"

    def decode_and_verify(self, token: str) -> Tuple[bool, Optional[Dict[str, Any]], str]:
        """
        Validates JWT structure, signature, and expiration.
        Returns: (is_valid: bool, payload: dict | None, reason: str)
        """
        parts = token.strip().split(".")
        if len(parts) != 3:
            return False, None, "Malformed JWT: expected 3 dot-separated parts."

        hdr_b64, pay_b64, sig_b64 = parts
        signing_input = f"{hdr_b64}.{pay_b64}"

        # 1. Verify signature
        expected_sig = hmac.new(self.secret_key.encode("utf-8"), signing_input.encode("utf-8"), hashlib.sha256).digest()
        expected_sig_b64 = _b64url_encode(expected_sig)

        if not hmac.compare_digest(sig_b64, expected_sig_b64):
            return False, None, "Invalid token signature."

        # 2. Decode payload
        try:
            payload_bytes = _b64url_decode(pay_b64)
            payload = json.loads(payload_bytes.decode("utf-8"))
        except Exception as e:
            return False, None, f"Payload decoding error: {str(e)}"

        # 3. Check expiration
        now = int(time.time())
        exp = payload.get("exp")
        if exp is not None and now > exp:
            return False, None, f"Token expired at {exp} (current time: {now})."

        return True, payload, "Token is valid."


jwt_manager = JWTAuthManager()
