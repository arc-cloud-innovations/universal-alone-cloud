"""
ALONE — Error Analyzer
Categorizes action failures and diagnoses root causes across UI, OS permissions, and network boundaries.
"""

from enum import Enum
from typing import Dict, Any, Optional
from pydantic import BaseModel
from app.utils.logger import get_logger

logger = get_logger("recovery.error_analyzer")


class ErrorCategory(str, Enum):
    ELEMENT_NOT_FOUND = "ELEMENT_NOT_FOUND"
    PERMISSION_DENIED = "PERMISSION_DENIED"
    TIMEOUT = "TIMEOUT"
    APP_NOT_RUNNING = "APP_NOT_RUNNING"
    NETWORK_FAILURE = "NETWORK_FAILURE"
    SYSTEM_RESTRICTION = "SYSTEM_RESTRICTION"
    UNKNOWN = "UNKNOWN"


class ErrorDiagnosis(BaseModel):
    category: ErrorCategory
    recoverable: bool
    root_cause: str
    suggested_strategy: str


class ErrorAnalyzer:
    """Analyzes runtime execution failures to guide intelligent recovery."""

    @staticmethod
    def analyze(action_type: str, error_message: str, context: Optional[Dict[str, Any]] = None) -> ErrorDiagnosis:
        err_lower = (error_message or "").lower()

        if "permission" in err_lower or "accessibility" in err_lower or "denied" in err_lower:
            return ErrorDiagnosis(
                category=ErrorCategory.PERMISSION_DENIED,
                recoverable=False,
                root_cause="OS permission not granted (e.g. Accessibility or Screen Recording).",
                suggested_strategy="Prompt user to enable required permissions in System Settings."
            )

        if "not found" in err_lower or "missing" in err_lower or "cannot locate" in err_lower:
            return ErrorDiagnosis(
                category=ErrorCategory.ELEMENT_NOT_FOUND,
                recoverable=True,
                root_cause="Target UI element was not detected in active window hierarchy.",
                suggested_strategy="Re-observe screen, use fuzzy accessibility search, or keyboard fallback."
            )

        if "timeout" in err_lower or "timed out" in err_lower:
            return ErrorDiagnosis(
                category=ErrorCategory.TIMEOUT,
                recoverable=True,
                root_cause="Action timed out waiting for window/element to become responsive.",
                suggested_strategy="Wait 1 second, re-focus window, and re-attempt."
            )

        if "app" in err_lower or "not running" in err_lower or "terminated" in err_lower:
            return ErrorDiagnosis(
                category=ErrorCategory.APP_NOT_RUNNING,
                recoverable=True,
                root_cause="Target application is not launched or foregrounded.",
                suggested_strategy="Launch application via OPEN_APPLICATION first."
            )

        if "network" in err_lower or "connection" in err_lower or "unreachable" in err_lower:
            return ErrorDiagnosis(
                category=ErrorCategory.NETWORK_FAILURE,
                recoverable=True,
                root_cause="Network connection lost or request failed.",
                suggested_strategy="Verify Wi-Fi status and retry."
            )

        return ErrorDiagnosis(
            category=ErrorCategory.UNKNOWN,
            recoverable=False,
            root_cause=error_message or "Unknown failure",
            suggested_strategy="Request user clarification or abort action."
        )
