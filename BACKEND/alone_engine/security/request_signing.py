"""ALONE Security — HMAC-SHA256 Request Signing for Worker <-> Vercel Bridge."""

import hashlib
import hmac
import os
import time
from fastapi import HTTPException


def get_worker_hmac_secret() -> str:
    return os.environ.get("ALONE_WORKER_HMAC_SECRET", "").strip()


def sign_worker_payload(worker_id: str, timestamp: str, body_bytes: bytes, secret: str) -> str:
    msg = f"{worker_id}.{timestamp}.".encode("utf-8") + body_bytes
    return hmac.new(secret.encode("utf-8"), msg, hashlib.sha256).hexdigest()


def verify_worker_signature(
    worker_id: str,
    timestamp: str,
    signature: str,
    body_bytes: bytes,
    max_skew_seconds: int = 300,
) -> None:
    """Verifies worker HMAC signature and prevents replay attacks."""
    secret = get_worker_hmac_secret()
    if not secret:
        if os.environ.get("ALONE_ALLOW_DEV_UNSIGNED_WORKER", "0") == "1":
            return
        raise HTTPException(status_code=500, detail="ALONE_WORKER_HMAC_SECRET not configured")

    if not worker_id or not timestamp or not signature:
        raise HTTPException(status_code=401, detail="Missing worker authentication headers")

    try:
        ts_val = int(timestamp)
    except ValueError:
        raise HTTPException(status_code=401, detail="Invalid worker timestamp header")

    if abs(int(time.time()) - ts_val) > max_skew_seconds:
        raise HTTPException(status_code=401, detail="Worker signature timestamp expired")

    expected = sign_worker_payload(worker_id, timestamp, body_bytes, secret)
    if not hmac.compare_digest(expected, signature):
        raise HTTPException(status_code=401, detail="Invalid worker HMAC signature")
