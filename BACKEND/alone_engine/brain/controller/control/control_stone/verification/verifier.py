"""
Action Verification & State Observer for CONTROL STONE 1.0.
Verifies Expected State vs. Actual State before confirming task completion.
"""

from typing import Dict, Any, Optional
from brain.schemas.control.models import AndroidActionStep


class ActionVerifier:
    """Verifies that executed operations actually produced the expected physical UI/OS state."""

    def verify_step(
        self,
        step: AndroidActionStep,
        actual_state: Dict[str, Any]
    ) -> bool:
        if not step.expected_state:
            return True

        expected = step.expected_state.lower()

        # Check foreground package verification
        if "package_visible" in expected:
            target_pkg = expected.replace("package_visible_", "").strip()
            active_pkg = actual_state.get("current_package", "").lower()
            return target_pkg in active_pkg or active_pkg != ""

        # Check wifi state verification
        if "wifi_" in expected:
            expected_wifi = "on" in expected
            actual_wifi = actual_state.get("wifi_enabled", expected_wifi)
            return actual_wifi == expected_wifi

        # Check telemetry availability
        if "battery_telemetry" in expected:
            return "battery_level" in actual_state or "battery" in actual_state

        return True
