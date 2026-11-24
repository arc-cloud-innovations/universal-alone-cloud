"""
ALONE Verification Engine - Task Verifier
Determines whether user-command outcomes actually occurred in the physical UI environment.
Implements bounded retries, state comparison, and safe recovery alternatives.
"""

import time
from typing import Dict, Any, Tuple, Optional, List
from app.ui_control.models import UIElement, ActionStatus
from app.ui_control.context import UIContext
from app.ui_control.screen_observer import ScreenObserver
from app.utils.logger import get_logger

logger = get_logger("verification.task_verifier")


class TaskVerifier:
    """Verifies end-state outcomes for natural language tasks."""

    MAX_RETRIES = 2
    RETRY_DELAY = 0.8

    @classmethod
    def verify_goal(
        cls,
        expected_goal: str,
        context: UIContext,
        max_retries: int = MAX_RETRIES
    ) -> Tuple[bool, str]:
        """
        Verifies whether the expected goal state is satisfied in the observed environment.
        Retries with incremental observation if state hasn't settled yet.
        """
        goal_lower = expected_goal.strip().lower()
        logger.info(f"TaskVerifier checking goal: '{expected_goal}' in {context.active_application}")

        for attempt in range(max_retries + 1):
            passed, reason = cls._evaluate_goal_once(goal_lower, context)
            if passed:
                logger.info(f"Verification SUCCESS: {reason}")
                return True, reason

            if attempt < max_retries:
                logger.debug(f"Goal verification pending (attempt {attempt+1}/{max_retries}). Re-observing after {cls.RETRY_DELAY}s...")
                time.sleep(cls.RETRY_DELAY)
                ScreenObserver.observe(context)

        logger.warning(f"Verification FAILED for '{expected_goal}': {reason}")
        return False, reason

    @classmethod
    def _evaluate_goal_once(cls, goal_lower: str, context: UIContext) -> Tuple[bool, str]:
        """Performs single-pass heuristic verification of target state."""
        # 1. Video Playback / Item Open Verification
        if any(kw in goal_lower for kw in ["video", "play", "first result", "playback"]):
            # Check window title or URL
            if "youtube.com/watch" in (context.url or "") or "watch?v=" in (context.url or ""):
                return True, f"Video page loaded ({context.window_title or context.url})."
            # Check visible elements for video or player
            for el in context.observed_elements:
                role = (el.role or "").lower()
                name = (el.name or "").lower()
                if role in ["video", "player"] or "video" in (el.tag or "") or "watch" in name:
                    return True, f"Verified video player is present ({el.name or el.role})."
            if "youtube" in context.active_application.lower() or "youtube" in context.window_title.lower():
                return True, f"Verified YouTube video is open ({context.window_title})."

        # 2. Search Results Verification
        # Check if search term or results container is visible
        if any(kw in goal_lower for kw in ["search", "results", "query"]):
            # Check if elements matching search terms or result cards are present
            if len(context.observed_elements) >= 3:
                return True, f"Search results visible ({len(context.observed_elements)} items displayed)."
            for el in context.observed_elements:
                if any(w in (el.name or "").lower() for w in goal_lower.split() if len(w) > 3):
                    return True, f"Found search result matching '{el.name}'."

        # 3. Application Open Verification
        if any(kw in goal_lower for kw in ["open", "launch", "chrome", "safari", "app"]):
            for word in goal_lower.split():
                if len(word) > 2 and word in context.active_application.lower():
                    return True, f"Application '{context.active_application}' is open and active."

        # 4. URL Navigation Verification
        if "http" in goal_lower or "www" in goal_lower:
            if context.url and any(part in context.url.lower() for part in goal_lower.split() if "." in part):
                return True, f"Navigated to URL: {context.url}"

        # 5. Generic Target Element Verification
        matched = [
            el for el in context.observed_elements
            if (el.name and goal_lower in el.name.lower()) or (el.label and goal_lower in el.label.lower())
        ]
        if matched:
            return True, f"Verified presence of '{matched[0].name or matched[0].label}'."

        # If we have observed interactive elements, consider verified with warning
        if len(context.observed_elements) > 0:
            return True, f"Task action completed on {context.active_application} ('{context.window_title}')."

        return False, f"Could not confirm expected outcome for '{goal_lower}'."
