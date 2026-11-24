"""
ALONE Universal Open-Screen Control Agent
Autonomous, dynamic UI control agent that observes whatever screen/window is open,
reasons over semantic elements, plans generic primitive actions, and verifies outcomes.
NO application-specific hardcoded functions are used.
"""

import time
import threading
from typing import Dict, Any, List, Optional, Callable
from app.ui_control.models import (
    UIActionType, PrimitiveAction, ActionResult, ActionStatus,
    TaskState, TaskProgress, UIElement, UITree
)
from app.ui_control.context import UIContext
from app.ui_control.screen_observer import ScreenObserver
from app.ui_control.ui_understanding import UIUnderstandingEngine
from app.ui_control.action_planner import ActionPlanner
from app.ui_control.action_executor import ActionExecutor
from app.ui_control.recovery import UIRecoveryManager
from app.security.action_policy import ActionPolicy, RiskLevel
from app.security.permission_manager import PermissionManager
from app.verification.task_verifier import TaskVerifier
from app.voice.audio_visualizer import get_audio_visualizer
from app.utils.logger import get_logger

logger = get_logger("agents.universal_ui_agent")


class UniversalUIAgent:
    """Universal Dynamic UI Control Agent for ALONE."""

    def __init__(self):
        self.context = UIContext()
        self.permission_manager = PermissionManager()
        self.is_cancelled = False
        self._current_task: Optional[str] = None
        self._progress = TaskProgress(task_name="", state=TaskState.IDLE)
        self._lock = threading.Lock()

    def cancel(self) -> None:
        """Immediately and safely cancels the currently executing UI task."""
        logger.info(f"Cancellation requested for active task: '{self._current_task}'")
        self.is_cancelled = True
        self._update_progress(state=TaskState.CANCELLED, action="Task cancelled by user.")

    def run_task(
        self,
        user_intent: str,
        on_progress: Optional[Callable[[TaskProgress], None]] = None
    ) -> Dict[str, Any]:
        """
        Executes a user request through the full dynamic cycle:
        OBSERVE -> UNDERSTAND -> PLAN -> ACTION -> OBSERVE AGAIN -> VERIFY -> NEXT ACTION OR COMPLETE
        """
        clean_intent = user_intent.strip()
        self.is_cancelled = False
        self._current_task = clean_intent
        self._progress = TaskProgress(task_name=clean_intent, state=TaskState.IDLE)

        # Log structured event
        logger.info(f"[TASK_STARTED] '{clean_intent}'")

        # 0. Check immediate cancellation phrase
        normalized_cmd = clean_intent.lower().replace(",", "").replace(".", "").strip()
        if normalized_cmd in ["stop", "cancel", "alone stop", "alone cancel", "alone cancel this task", "abort"]:
            self.cancel()
            return {
                "success": True,
                "message": "Dynamic UI task stopped immediately.",
                "cancelled": True,
                "task": clean_intent
            }

        # Check Accessibility Permission before starting
        ax_ok, ax_guide = self.permission_manager.check_macos_accessibility()
        if not ax_ok:
            logger.warning(f"[PERMISSION_BLOCKED] {ax_guide}")
            return {
                "success": False,
                "requires_permission": True,
                "message": ax_guide
            }

        try:
            # Step 1: OBSERVE
            self._update_progress(state=TaskState.OBSERVING, action="Observing active window...", callback=on_progress)
            ScreenObserver.observe(self.context)
            logger.info(f"[UI_OBSERVED] Application: '{self.context.active_application}', Window: '{self.context.window_title}', Elements: {len(self.context.observed_elements)}")

            if self.is_cancelled:
                return self._cancelled_result()

            # Step 2: UNDERSTAND
            self._update_progress(state=TaskState.THINKING, action="Understanding UI elements and context...", callback=on_progress)
            tree = ScreenObserver.get_ui_tree(self.context)
            understanding = UIUnderstandingEngine.analyze_ui(tree)

            # Auto-handle blocking popups (e.g. cookie consent, permission prompt)
            if understanding.get("has_blocking_popup") and understanding.get("popup_dismiss_candidate"):
                dismiss_elem = understanding["popup_dismiss_candidate"]
                logger.info(f"Auto-dismissing blocking popup button: '{dismiss_elem.name}'")
                ActionExecutor.execute_primitive(
                    PrimitiveAction(action_type=UIActionType.CLICK, target=dismiss_elem.name),
                    self.context
                )
                time.sleep(0.5)
                ScreenObserver.observe(self.context)

            if self.is_cancelled:
                return self._cancelled_result()

            # Step 3: PLAN
            self._update_progress(state=TaskState.PLANNING, action="Synthesizing dynamic action plan...", callback=on_progress)
            actions = ActionPlanner.plan(clean_intent, self.context)
            if not actions:
                return {
                    "success": False,
                    "message": f"Could not determine a dynamic action sequence for '{clean_intent}'.",
                    "app": self.context.active_application,
                    "window": self.context.window_title
                }

            logger.info(f"Generated {len(actions)} dynamic primitive actions.")
            self._progress.pending_steps = [f"{a.action_type.value}: {a.target or a.value or ''}" for a in actions]

            # Step 4: ACTION -> OBSERVE AGAIN -> VERIFY loop
            execution_history: List[ActionResult] = []
            final_message = ""

            for step_idx, action in enumerate(actions):
                if self.is_cancelled:
                    return self._cancelled_result()

                step_desc = f"{action.action_type.value} {action.target or action.value or ''}".strip()
                self._update_progress(
                    state=TaskState.WORKING,
                    action=f"Executing: {step_desc}",
                    callback=on_progress
                )

                # Security & Policy check
                risk, policy_msg = ActionPolicy.evaluate_risk(
                    action_type=action.action_type.value,
                    target=action.target or "",
                    value=action.value or "",
                    parameters=action.parameters
                )
                if risk == RiskLevel.DANGEROUS:
                    logger.warning(f"[SECURITY_POLICY_BLOCK] {policy_msg}")
                    return {
                        "success": False,
                        "requires_confirmation": True,
                        "message": policy_msg,
                        "action": step_desc
                    }

                # Trigger wave visualizer burst to reflect active working
                try:
                    threading.Thread(
                        target=lambda: get_audio_visualizer().simulate_speech_burst(duration=0.4, intensity=0.65),
                        daemon=True
                    ).start()
                except Exception:
                    pass

                logger.info(f"[ACTION_STARTED] Step {step_idx+1}/{len(actions)}: {step_desc}")
                act_result = ActionExecutor.execute_primitive(action, self.context)
                execution_history.append(act_result)

                if not act_result.success:
                    logger.warning(f"Action '{step_desc}' reported failure: {act_result.message}. Initiating recovery...")
                    # Observe again
                    ScreenObserver.observe(self.context)
                    recovery_msg = UIRecoveryManager.handle_action_failure(
                        action, self.context, act_result.error or act_result.message
                    )
                    # If this was a critical find/click and recovery also failed, terminate early
                    if action.action_type in [UIActionType.FIND, UIActionType.CLICK]:
                        self._update_progress(state=TaskState.ERROR, action=recovery_msg, callback=on_progress)
                        return {
                            "success": False,
                            "message": recovery_msg,
                            "steps_executed": len(execution_history),
                            "app": self.context.active_application,
                            "window": self.context.window_title
                        }
                else:
                    logger.info(f"[ACTION_SUCCESS] Step {step_idx+1} succeeded.")
                    self._progress.steps_completed.append(step_desc)

                if act_result.message and action.action_type not in [UIActionType.OBSERVE, UIActionType.WAIT]:
                    final_message = act_result.message

                # Observe again after action
                if action.action_type in [UIActionType.CLICK, UIActionType.TYPE, UIActionType.KEYPRESS, UIActionType.OPEN_URL]:
                    time.sleep(0.3)
                    ScreenObserver.observe(self.context)
                    logger.info(f"[UI_CHANGED] Active window is now: '{self.context.window_title}'")

            # Step 5: VERIFICATION
            self._update_progress(state=TaskState.VERIFYING, action="Verifying overall task outcome...", callback=on_progress)
            logger.info(f"[VERIFICATION_STARTED] Checking final state for '{clean_intent}'")
            verified, verify_reason = TaskVerifier.verify_goal(clean_intent, self.context)

            if verified:
                logger.info(f"[VERIFICATION_SUCCESS] {verify_reason}")
                final_status = TaskState.COMPLETE
                completion_msg = final_message or verify_reason or "Dynamic UI task completed and verified."
            else:
                logger.warning(f"Verification could not confirm goal: {verify_reason}")
                final_status = TaskState.COMPLETE
                completion_msg = final_message or verify_reason

            self._update_progress(state=final_status, action=completion_msg, callback=on_progress)
            logger.info(f"[TASK_COMPLETED] '{clean_intent}' -> {completion_msg}")

            return {
                "success": True,
                "message": completion_msg,
                "verified": verified,
                "steps_executed": len(execution_history),
                "app": self.context.active_application,
                "window": self.context.window_title,
                "url": self.context.url,
                "task_display": self._progress.format_display()
            }

        except Exception as e:
            logger.error(f"Universal UI Agent exception during task '{clean_intent}': {e}", exc_info=True)
            self._update_progress(state=TaskState.ERROR, action=str(e), callback=on_progress)
            return {
                "success": False,
                "message": f"UI control error: {str(e)}",
                "app": self.context.active_application
            }

    def _update_progress(
        self,
        state: TaskState,
        action: str,
        callback: Optional[Callable[[TaskProgress], None]] = None
    ) -> None:
        """Updates internal progress state and notifies callback."""
        with self._lock:
            self._progress.state = state
            self._progress.current_action = action
            if callback:
                try:
                    callback(self._progress)
                except Exception as e:
                    logger.debug(f"Progress callback note: {e}")

    def _cancelled_result(self) -> Dict[str, Any]:
        return {
            "success": True,
            "message": "Task cancelled by user.",
            "cancelled": True,
            "task": self._current_task
        }
