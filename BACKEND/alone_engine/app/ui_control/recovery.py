"""
ALONE Dynamic UI Control Engine - Failure Recovery
Provides adaptive recovery loops when actions or element discoveries encounter obstacles.
"""

import time
from typing import Optional, Callable
from app.ui_control.action_primitives import UIElement, PrimitiveAction, ActionResult, UIActionType
from app.ui_control.context import UIContext
from app.ui_control.observer import UIObserver
from app.ui_control.element_finder import ElementFinder
from app.utils.logger import get_logger

logger = get_logger("ui_control.recovery")


class UIRecoveryManager:
    """Attempts adaptive retries and level fallbacks before reporting failure."""

    @classmethod
    def recover_element_search(cls, target_query: str, context: UIContext) -> Optional[UIElement]:
        """Performs re-observation, wait delays, and fuzzy alternative searches."""
        logger.info(f"Target '{target_query}' not initially found. Initiating adaptive recovery...")

        # 1. Wait briefly in case page or window is still rendering/loading
        time.sleep(0.8)
        UIObserver.observe(context)
        elem = ElementFinder.find(target_query, context)
        if elem:
            logger.info(f"Found target '{target_query}' after re-observation.")
            return elem

        # 2. Broader semantic alternative lookup
        if any(w in target_query.lower() for w in ["search", "box", "field", "input"]):
            for el in context.observed_elements:
                if el.role in ["textbox", "searchfield", "input"] or el.tag in ["input", "textarea"]:
                    logger.info(f"Fuzzy fallback selected general input element '{el.id}' for '{target_query}'")
                    return el

        # 3. Fallback to active focused element if available
        for el in context.observed_elements:
            if el.focused:
                logger.info(f"Selected currently focused element '{el.id}' as alternative.")
                return el

        logger.warning(f"Recovery failed to locate element for target '{target_query}'.")
        return None

    @classmethod
    def handle_action_failure(
        cls,
        action: PrimitiveAction,
        context: UIContext,
        error_msg: str
    ) -> str:
        """Formulates clear human-readable guidance when an operation cannot be completed."""
        return (
            f"I attempted to {action.action_type.value.lower()} '{action.target or action.value}' "
            f"on {context.active_application}, but the interface was not responsive ({error_msg}). "
            f"Current window is '{context.window_title}'."
        )
