import sys
from typing import Optional, Callable
from app.utils.logger import get_logger

logger = get_logger("security.confirmation")


class ConfirmationManager:
    """Handles explicit user confirmation for dangerous or destructive system operations."""

    def __init__(self, interactive_handler: Optional[Callable[[str], bool]] = None):
        self._interactive_handler = interactive_handler

    def request_confirmation(self, action_description: str) -> bool:
        """Requests explicit user confirmation before executing a potentially risky action."""
        logger.warning(f"Confirmation requested for dangerous action: {action_description}")

        if self._interactive_handler:
            return self._interactive_handler(action_description)

        # Default fallback to standard console confirmation if running interactively
        if sys.stdin.isatty():
            print(f"\n[SECURITY ALERT] Confirmation required for action:\n -> {action_description}")
            choice = input("Do you authorize ALONE to proceed? (yes/no): ").strip().lower()
            return choice in ("yes", "y")

        # Headless/daemon mode defaults to safe rejection
        logger.error("Headless mode: Dangerous action denied due to missing confirmation handler.")
        return False
