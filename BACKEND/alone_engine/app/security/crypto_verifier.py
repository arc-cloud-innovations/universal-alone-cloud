"""
ALONE — Enterprise Zero-Trust Cryptographic Verifier
Enforces HMAC-SHA256 request authentication, nonce replay prevention, and timestamp skew checks.
"""

import time
import hmac
import hashlib
import base64
from typing import Tuple, Dict, Set, Optional


class CryptographicVerifier:
    """Verifies incoming signed requests from Android and external companion clients."""

    def __init__(self, secret_key: str = "alone-default-dev-secret-key-32b", max_skew_seconds: int = 30):
        self.secret_key = secret_key
        self.max_skew_seconds = max_skew_seconds
        # In-memory nonce store (in production backed by Redis TTL keys)
        self._seen_nonces: Dict[str, float] = {}

    def _cleanup_old_nonces(self, current_time: float) -> None:
        cutoff = current_time - (self.max_skew_seconds * 2)
        expired = [n for n, ts in self._seen_nonces.items() if ts < cutoff]
        for n in expired:
            self._seen_nonces.pop(n, None)

    def verify_request(
        self,
        payload: str,
        timestamp_ms: int,
        nonce: str,
        signature_b64: str,
        custom_secret: Optional[str] = None
    ) -> Tuple[bool, str]:
        """
        Validates request signature, timestamp window, and nonce uniqueness.
        Returns: (is_valid: bool, reason: str)
        """
        now_ms = int(time.time() * 1000)
        skew_ms = abs(now_ms - timestamp_ms)

        # 1. Timestamp Freshness Check
        if skew_ms > (self.max_skew_seconds * 1000):
            return False, f"Request expired: timestamp skew of {skew_ms}ms exceeds max allowed {self.max_skew_seconds * 1000}ms"

        # 2. Nonce Replay Prevention
        current_time = time.time()
        self._cleanup_old_nonces(current_time)
        if nonce in self._seen_nonces:
            return False, f"Replay attack detected: Nonce '{nonce}' has already been consumed."
        self._seen_nonces[nonce] = current_time

        # 3. Canonical String Construction: "<timestamp>:<nonce>:<payload>"
        canonical = f"{timestamp_ms}:{nonce}:{payload}"

        # 4. Signature Computation & Constant-Time Verification
        secret = (custom_secret or self.secret_key).encode("utf-8")
        computed_hmac = hmac.new(secret, canonical.encode("utf-8"), hashlib.sha256).digest()
        computed_b64 = base64.b64encode(computed_hmac).decode("utf-8")

        if not hmac.compare_digest(computed_b64, signature_b64):
            return False, "Cryptographic signature mismatch: request payload was tampered or invalid secret key."

        return True, "Signature verified successfully."


# Global singleton verifier
crypto_verifier = CryptographicVerifier()
