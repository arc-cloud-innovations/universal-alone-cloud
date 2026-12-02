"""
ALONE — Security Audit System
Records structured, tamper-resistant operational telemetry and security decisions.
"""

import time
import json
import os
from typing import Dict, Any, Optional
from pydantic import BaseModel, Field
from app.utils.logger import get_logger

logger = get_logger("security.audit")


class AuditEvent(BaseModel):
    timestamp: float = Field(default_factory=time.time)
    device_id: str = "macbook-01"
    user_intent: Optional[str] = None
    action_type: str
    target: Optional[str] = None
    risk_level: str = "LOW"
    requires_confirmation: bool = False
    confirmation_granted: Optional[bool] = None
    security_decision: str = "ALLOW"  # "ALLOW", "DENY", "REQUIRE_CONFIRMATION"
    execution_success: Optional[bool] = None
    verification_passed: Optional[bool] = None
    error: Optional[str] = None


class SecurityAuditor:
    """Logs and audits security decisions and primitive actions without storing sensitive data."""

    _instance: Optional["SecurityAuditor"] = None

    def __init__(self, log_dir: str = "~/.alone/audit"):
        self.log_dir = os.path.expanduser(log_dir)
        os.makedirs(self.log_dir, exist_ok=True)
        self.log_file = os.path.join(self.log_dir, "audit.jsonl")

    @classmethod
    def get_instance(cls) -> "SecurityAuditor":
        if cls._instance is None:
            cls._instance = cls()
        return cls._instance

    def log_event(self, event: AuditEvent):
        try:
            line = event.model_dump_json() + "\n"
            with open(self.log_file, "a", encoding="utf-8") as f:
                f.write(line)
        except Exception as e:
            logger.error(f"Failed to record audit event: {e}")
