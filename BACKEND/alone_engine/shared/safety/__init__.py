"""Shared Zero-Trust Safety and Permissions Engine."""
import re
from typing import Dict, Any

class SafetyPolicy:
    @staticmethod
    def assess_risk(task: str) -> str:
        t = task.lower()
        if any(w in t for w in ["rm -rf", "delete all", "drop database", "format disk"]):
            return "DANGEROUS"
        if any(w in t for w in ["open", "launch", "start", "run"]):
            return "DEVICE_ACTION"
        return "SAFE_READ_ONLY"

    @staticmethod
    def is_permission_required(risk: str) -> bool:
        return risk in ["DANGEROUS", "RESTRICTED"]
