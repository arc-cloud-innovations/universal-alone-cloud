"""ALONE Monitoring — Structured Execution Logging & Secret Redaction."""

import json
import logging
import re
from typing import Any, Dict, Optional

logger = logging.getLogger("alone.cloud.observability")

_SECRET_PATTERN = re.compile(r"(eyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+|sb_secret_[A-Za-z0-9_-]+|ghp_[A-Za-z0-9]+)")


def redact_secrets(text: str) -> str:
    if not text:
        return ""
    return _SECRET_PATTERN.sub("[REDACTED_SECRET]", text)


def log_structured(
    event: str,
    *,
    request_id: Optional[str] = None,
    task_id: Optional[str] = None,
    event_id: Optional[str] = None,
    connection_id: Optional[str] = None,
    session_id: Optional[str] = None,
    user_id: Optional[str] = None,
    latency_ms: Optional[float] = None,
    extra: Optional[Dict[str, Any]] = None,
) -> None:
    record: Dict[str, Any] = {
        "event": event,
        "request_id": request_id,
        "task_id": task_id,
        "event_id": event_id,
        "connection_id": connection_id,
        "session_id": session_id,
        "user_id": user_id,
        "latency_ms": latency_ms,
    }
    if extra:
        record["extra"] = extra
    logger.info(redact_secrets(json.dumps({k: v for k, v in record.items() if v is not None})))
