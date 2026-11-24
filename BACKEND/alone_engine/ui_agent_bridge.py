"""
ALONE UI Agent Bridge
=====================
Bridges the System-Wide Voice Assistant to the Universal UI Control Agent.
Orchestrates real-time state machine transitions and floating overlay feedback across:
  OBSERVE -> UNDERSTAND -> PLAN -> ACTION -> VERIFY -> SPEAKING -> COMPLETE
"""

import time
from typing import Dict, Any, Optional

from app.agents.universal_ui_agent import UniversalUIAgent
from app.ui_control.models import TaskState, TaskProgress
from session_controller import session_controller, AssistantSystemState
from floating_overlay import floating_overlay
from system_context import get_active_system_context


class UIAgentBridge:
    """Connects user intents to the autonomous Universal UI Control Agent with live state feedback."""

    def __init__(self):
        self.agent = UniversalUIAgent()

    def execute_task(self, command: str, context: Optional[Dict[str, Any]] = None) -> Dict[str, Any]:
        """
        Executes a dynamic UI control task using the universal primitives:
        OBSERVE, FIND, READ, CLICK, FOCUS, TYPE, KEYPRESS, SCROLL, SELECT, WAIT, OPEN, VERIFY.
        Updates session state and floating overlay dynamically.
        """
        if not context:
            context = get_active_system_context()

        target_app = context.get("active_app", "Desktop")

        def on_progress(progress: TaskProgress):
            state_str = str(progress.state.value if hasattr(progress.state, "value") else progress.state).upper()
            action_desc = progress.action or f"Executing on {target_app}..."

            # Map TaskProgress state to AssistantSystemState
            if "OBSERV" in state_str:
                session_controller.transition_to(AssistantSystemState.OBSERVING, detail=action_desc)
                floating_overlay.set_state("OBSERVING", action_desc)
            elif "THINK" in state_str or "PLAN" in state_str:
                session_controller.transition_to(AssistantSystemState.PLANNING, detail=action_desc)
                floating_overlay.set_state("PLANNING", action_desc)
            elif "ACT" in state_str or "WORK" in state_str:
                session_controller.transition_to(AssistantSystemState.WORKING, detail=action_desc)
                floating_overlay.set_state("WORKING", action_desc)
            elif "VERIF" in state_str:
                session_controller.transition_to(AssistantSystemState.VERIFYING, detail=action_desc)
                floating_overlay.set_state("VERIFYING", action_desc)
            elif "COMPLET" in state_str:
                session_controller.transition_to(AssistantSystemState.COMPLETE, detail=action_desc)
                floating_overlay.set_state("COMPLETE", action_desc)

        # 1. Transition to OBSERVING
        session_controller.transition_to(AssistantSystemState.OBSERVING, detail=f"Observing {target_app} window")
        floating_overlay.set_state("OBSERVING", f"Inspecting {target_app}...")

        # 2. Run Universal UI Agent task
        result = self.agent.run_task(command, on_progress=on_progress)

        # 3. Handle outcome
        if result.get("success"):
            msg = result.get("message") or f"Successfully completed action in {target_app}."
            session_controller.transition_to(AssistantSystemState.COMPLETE, detail=msg)
            floating_overlay.set_state("COMPLETE", msg)
        elif result.get("requires_permission"):
            msg = result.get("message", "Accessibility permission required.")
            session_controller.transition_to(AssistantSystemState.ERROR, detail=msg)
            floating_overlay.set_state("ERROR", msg)
        else:
            msg = result.get("message") or "Action attempted on active window."
            session_controller.transition_to(AssistantSystemState.COMPLETE, detail=msg)
            floating_overlay.set_state("COMPLETE", msg)

        return result

    def cancel_task(self):
        """Immediately aborts the active UI agent task."""
        self.agent.cancel()
        session_controller.transition_to(AssistantSystemState.IDLE, detail="Task cancelled by user")
        floating_overlay.set_state("IDLE", "Task cancelled.")


# Global bridge singleton
ui_agent_bridge = UIAgentBridge()
