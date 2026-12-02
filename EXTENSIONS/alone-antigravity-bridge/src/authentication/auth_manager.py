"""Authentication, HMAC-SHA256 signing, replay protection, and user ownership checks."""

import hashlib
import hmac
import secrets
import time
from dataclasses import dataclass
from typing import Dict, Optional


@dataclass
class CredentialBundle:
    device_id: str
    token: str
    issued_at: int
    expires_at: int

    def is_expired(self, now: Optional[int] = None) -> bool:
        ts = int(time.time()) if now is None else now
        return ts >= self.expires_at


class AuthenticationManager:
    """Manages short-lived credentials, HMAC request signing, and replay protection."""

    def __init__(self, device_id: str, shared_secret: str = "", replay_window_s: int = 300) -> None:
        self.device_id = device_id
        self._secret = shared_secret
        self.replay_window_s = replay_window_s
        self._seen_nonces: Dict[str, int] = {}
        self._credential: Optional[CredentialBundle] = None

    def set_secret(self, shared_secret: str) -> None:
        self._secret = shared_secret

    def issue_short_lived_credential(self, ttl_s: int = 900) -> CredentialBundle:
        now = int(time.time())
        self._credential = CredentialBundle(
            device_id=self.device_id,
            token=secrets.token_urlsafe(32),
            issued_at=now,
            expires_at=now + ttl_s,
        )
        return self._credential

    def rotate_credential(self, ttl_s: int = 900) -> CredentialBundle:
        return self.issue_short_lived_credential(ttl_s=ttl_s)

    def sign_request(self, body: bytes, timestamp: Optional[int] = None) -> Dict[str, str]:
        if not self._secret:
            raise PermissionError("Shared HMAC secret is not configured.")
        ts = str(int(time.time()) if timestamp is None else timestamp)
        msg = f"{self.device_id}.{ts}.".encode("utf-8") + body
        sig = hmac.new(self._secret.encode("utf-8"), msg, hashlib.sha256).hexdigest()
        return {
            "X-Alone-Worker-Id": self.device_id,
            "X-Alone-Timestamp": ts,
            "X-Alone-Signature": sig,
        }

    def verify_request(
        self,
        worker_id: str,
        timestamp_str: str,
        signature: str,
        body: bytes,
        now: Optional[int] = None,
    ) -> bool:
        if not self._secret or not worker_id or not signature:
            return False
        try:
            ts = int(timestamp_str)
        except ValueError:
            return False

        current = int(time.time()) if now is None else now
        if abs(current - ts) > self.replay_window_s:
            return False

        # Prune expired replay cache entries and reject exact replay
        self._seen_nonces = {k: v for k, v in self._seen_nonces.items() if current - v <= self.replay_window_s}
        replay_key = f"{worker_id}:{ts}:{signature}"
        if replay_key in self._seen_nonces:
            return False

        msg = f"{worker_id}.{ts}.".encode("utf-8") + body
        expected = hmac.new(self._secret.encode("utf-8"), msg, hashlib.sha256).hexdigest()
        if not hmac.compare_digest(expected, signature):
            return False

        self._seen_nonces[replay_key] = current
        return True

    @staticmethod
    def verify_task_ownership(task_user_id: str, actor_user_id: str) -> bool:
        return bool(task_user_id and actor_user_id and task_user_id == actor_user_id)
