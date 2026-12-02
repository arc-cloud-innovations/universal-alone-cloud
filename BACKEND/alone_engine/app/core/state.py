"""
ALONE Core State Definition
===========================
Exports AssistantState and StateMachine with 15 official operational states.
"""

from app.core.state_machine import AssistantState, ALLOWED_TRANSITIONS, StateMachine, global_state_machine

__all__ = ["AssistantState", "ALLOWED_TRANSITIONS", "StateMachine", "global_state_machine"]
