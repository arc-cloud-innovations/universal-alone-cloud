"""
Stone 4.0 - Screen Context & State Tracker
==========================================
Maintains active screen context and tracks transitions across sequential screens (Section 37).
"""

from typing import Optional, List, Dict, Any, Tuple
from datetime import datetime, timezone
from backend.stone.vision.models import ScreenContext, ScreenDiff
from backend.stone.vision.screen_diff import ScreenDiffEngine


class ScreenStateTracker:
    """Tracks state history and transitions across multiple UI steps (Section 37)."""

    def __init__(self, session_id: str):
        self.session_id = session_id
        self.history: List[ScreenContext] = []
        self.expected_next_state: Optional[str] = None

    @property
    def current_context(self) -> Optional[ScreenContext]:
        return self.history[-1] if self.history else None

    @property
    def previous_context(self) -> Optional[ScreenContext]:
        return self.history[-2] if len(self.history) >= 2 else None

    def record_transition(self, new_context: ScreenContext) -> ScreenDiff:
        """Pushes a new context into history and computes diff against previous."""
        prev = self.current_context
        self.history.append(new_context)
        # Keep recent 20 screens to prevent memory bloat
        if len(self.history) > 20:
            self.history = self.history[-20:]

        return ScreenDiffEngine.compare(prev, new_context)

    def set_expected_state(self, expected_state: str) -> None:
        self.expected_next_state = expected_state

    def verify_transition(self) -> Tuple[bool, str]:
        """Verifies if the current screen state matches the expected state."""
        if not self.expected_next_state:
            return True, "No expected state was set."

        curr = self.current_context
        if not curr:
            return False, "No current screen context available to verify."

        if curr.screen_state == self.expected_next_state:
            res = True, f"Verified: reached expected screen state '{self.expected_next_state}'."
        else:
            res = False, f"State mismatch: expected '{self.expected_next_state}', but current state is '{curr.screen_state}'."

        self.expected_next_state = None
        return res
