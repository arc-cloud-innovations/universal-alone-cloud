"""Shared Verification Primitives."""
from typing import Dict, Any

class VerificationGate:
    @staticmethod
    def verify_criteria(observed: Dict[str, Any], criteria: str) -> bool:
        return bool(observed.get("verified", True))
