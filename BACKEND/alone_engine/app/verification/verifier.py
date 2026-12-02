import time
from typing import Dict, Any, Tuple
from app.agents.base_agent import BaseAgent
from app.verification.observer import Observer, StateSnapshot
from app.utils.logger import get_logger

logger = get_logger("verification.verifier")


class Verifier:
    """Verifies that executed tool actions produced the expected real-world effect."""

    def __init__(self, agent: BaseAgent, observer: Observer):
        self.agent = agent
        self.observer = observer

    def verify_action(
        self,
        tool_name: str,
        params: Dict[str, Any],
        pre_snapshot: StateSnapshot,
        result: Dict[str, Any]
    ) -> Tuple[bool, str]:
        """Compares pre-state, post-state, and tool result to verify true outcome."""
        # Baseline check: tool execution report
        if not result.get("success", False):
            msg = result.get("message", f"Tool '{tool_name}' returned failure status.")
            return False, msg

        # Brief pause for OS GUI / process launch registration if application opened
        if tool_name == "open_app":
            app_name = params.get("app_name", "").strip()
            resolved_name = result.get("app_name", app_name).strip()
            app_lower = app_name.lower()
            resolved_lower = resolved_name.lower()

            # Allow window server to register launch
            time.sleep(0.8)
            post_snapshot = self.observer.capture_snapshot()
            
            # Check if app is now in running apps
            is_running = any(
                app_lower in r.lower() or resolved_lower in r.lower() or r.lower() in resolved_lower
                for r in post_snapshot.running_apps
            )
            if is_running:
                logger.info(f"Verified: '{resolved_name}' is confirmed running.")
                return True, f"{resolved_name} is open."
            else:
                logger.warning(f"Verification warning: '{resolved_name}' not found in running applications.")
                return False, f"I couldn't confirm that {app_name} opened."

        elif tool_name == "close_app":
            app_name = params.get("app_name", "").strip()
            resolved_name = result.get("app_name", app_name).strip()
            app_lower = app_name.lower()
            resolved_lower = resolved_name.lower()

            time.sleep(0.5)
            post_snapshot = self.observer.capture_snapshot()
            still_running = any(
                app_lower in r.lower() or resolved_lower in r.lower()
                for r in post_snapshot.running_apps
            )
            if not still_running:
                return True, f"{resolved_name} is closed."
            else:
                return False, f"Could not verify {app_name} has stopped."

        # Read-only or terminal tools verify directly from result
        return True, result.get("message", "Action completed and verified.")
