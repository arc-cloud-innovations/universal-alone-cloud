"""Secret-redacting logger and diagnostic snapshot for ALONE Antigravity Bridge."""

import logging
import re
from dataclasses import dataclass, field
from enum import Enum
from typing import List, Optional

_SECRET_PATTERN = re.compile(
    r"(gh[pousr]_[A-Za-z0-9_]{8,}|eyJ[A-Za-z0-9_\-]{10,}\.[A-Za-z0-9_\-]{10,}|"
    r"Bearer\s+[A-Za-z0-9\-._~+/]+=*|-----BEGIN [A-Z ]+PRIVATE KEY-----[\s\S]+?-----END [A-Z ]+PRIVATE KEY-----)"
)


def redact_secrets(text: str) -> str:
    """Redacts tokens, JWTs, and private keys from log output."""
    return _SECRET_PATTERN.sub("[REDACTED]", text)


class _RedactingFilter(logging.Filter):
    def filter(self, record: logging.LogRecord) -> bool:
        if isinstance(record.msg, str):
            record.msg = redact_secrets(record.msg)
        if record.args:
            record.args = tuple(
                redact_secrets(a) if isinstance(a, str) else a for a in record.args
            )
        return True


def get_safe_logger(name: str) -> logging.Logger:
    """Returns a logger that automatically redacts credentials and tokens."""
    logger = logging.getLogger(name)
    if not logger.handlers:
        handler = logging.StreamHandler()
        handler.setFormatter(logging.Formatter("%(asctime)s [%(levelname)s] %(name)s: %(message)s"))
        handler.addFilter(_RedactingFilter())
        logger.addHandler(handler)
        logger.setLevel(logging.INFO)
    return logger


class ConnectionStatus(str, Enum):
    DISCONNECTED = "DISCONNECTED"
    CONNECTING = "CONNECTING"
    AUTHENTICATING = "AUTHENTICATING"
    CONNECTED = "CONNECTED"
    READY = "READY"
    BUSY = "BUSY"
    RECONNECTING = "RECONNECTING"
    ERROR = "ERROR"


@dataclass
class DiagnosticsSnapshot:
    extension_version: str = "1.0.0"
    antigravity_version: str = "unknown"
    connection_status: ConnectionStatus = ConnectionStatus.DISCONNECTED
    auth_status: str = "UNAUTHENTICATED"
    mcp_connected: bool = False
    active_session_id: Optional[str] = None
    last_sync_ms: Optional[int] = None
    recent_errors: List[str] = field(default_factory=list)

    def record_error(self, msg: str) -> None:
        self.recent_errors = (self.recent_errors + [redact_secrets(msg)])[-10:]
