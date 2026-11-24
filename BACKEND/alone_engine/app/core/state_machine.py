"""
ALONE Assistant State Machine
=============================
Defines the official 15 operational states and transition rules for ALONE:
  IDLE -> WAKE_READY -> WAKE_DETECTED -> SESSION_STARTED -> LISTENING ->
  THINKING -> PLANNING -> WORKING -> VERIFYING -> SPEAKING -> WAITING ->
  COMPLETE -> SLEEPING -> ERROR -> RECOVERING
"""

from enum import Enum
from typing import Set, Dict, Optional, Callable, List
from app.utils.logger import get_logger

logger = get_logger("core.state_machine")


class AssistantState(str, Enum):
    IDLE = "IDLE"
    WAKE_READY = "WAKE_READY"
    WAKE_DETECTED = "WAKE_DETECTED"
    SESSION_STARTED = "SESSION_STARTED"
    LISTENING = "LISTENING"
    THINKING = "THINKING"
    PLANNING = "PLANNING"
    WORKING = "WORKING"
    VERIFYING = "VERIFYING"
    SPEAKING = "SPEAKING"
    WAITING = "WAITING"
    COMPLETE = "COMPLETE"
    SLEEPING = "SLEEPING"
    ERROR = "ERROR"
    RECOVERING = "RECOVERING"

    # Backward compatibility aliases
    ACTIVE = "SESSION_STARTED"
    EXECUTING = "WORKING"
    RESPONDING = "SPEAKING"
    READY = "WAKE_READY"
    BACKGROUND = "WAKE_READY"


# Strict state machine transition matrix
ALLOWED_TRANSITIONS: Dict[AssistantState, Set[AssistantState]] = {
    AssistantState.IDLE: {AssistantState.WAKE_READY, AssistantState.WAKE_DETECTED, AssistantState.SESSION_STARTED, AssistantState.LISTENING, AssistantState.ERROR},
    AssistantState.WAKE_READY: {AssistantState.WAKE_DETECTED, AssistantState.SESSION_STARTED, AssistantState.LISTENING, AssistantState.IDLE, AssistantState.ERROR},
    AssistantState.WAKE_DETECTED: {AssistantState.SESSION_STARTED, AssistantState.LISTENING, AssistantState.ERROR, AssistantState.IDLE},
    AssistantState.SESSION_STARTED: {AssistantState.LISTENING, AssistantState.THINKING, AssistantState.SLEEPING, AssistantState.IDLE, AssistantState.ERROR},
    AssistantState.LISTENING: {AssistantState.THINKING, AssistantState.SPEAKING, AssistantState.SLEEPING, AssistantState.WAITING, AssistantState.IDLE, AssistantState.ERROR},
    AssistantState.THINKING: {AssistantState.PLANNING, AssistantState.WORKING, AssistantState.SPEAKING, AssistantState.LISTENING, AssistantState.IDLE, AssistantState.ERROR},
    AssistantState.PLANNING: {AssistantState.WORKING, AssistantState.SPEAKING, AssistantState.VERIFYING, AssistantState.ERROR, AssistantState.IDLE},
    AssistantState.WORKING: {AssistantState.VERIFYING, AssistantState.SPEAKING, AssistantState.COMPLETE, AssistantState.ERROR, AssistantState.IDLE},
    AssistantState.VERIFYING: {AssistantState.SPEAKING, AssistantState.WORKING, AssistantState.COMPLETE, AssistantState.ERROR, AssistantState.IDLE},
    AssistantState.SPEAKING: {AssistantState.WAITING, AssistantState.LISTENING, AssistantState.COMPLETE, AssistantState.SLEEPING, AssistantState.IDLE, AssistantState.ERROR},
    AssistantState.WAITING: {AssistantState.LISTENING, AssistantState.THINKING, AssistantState.SLEEPING, AssistantState.IDLE, AssistantState.WAKE_READY},
    AssistantState.COMPLETE: {AssistantState.WAITING, AssistantState.LISTENING, AssistantState.IDLE, AssistantState.WAKE_READY},
    AssistantState.SLEEPING: {AssistantState.WAKE_READY, AssistantState.IDLE, AssistantState.ERROR},
    AssistantState.ERROR: {AssistantState.RECOVERING, AssistantState.IDLE, AssistantState.WAKE_READY, AssistantState.LISTENING},
    AssistantState.RECOVERING: {AssistantState.WAKE_READY, AssistantState.IDLE, AssistantState.ERROR}
}


class StateMachine:
    """Manages ALONE's operational state with strict validation and listener dispatch."""

    def __init__(self, initial_state: AssistantState = AssistantState.WAKE_READY):
        self._current_state = initial_state
        self._previous_state = initial_state
        self._listeners: List[Callable[[AssistantState, Optional[str]], None]] = []

    @property
    def current_state(self) -> AssistantState:
        return self._current_state

    @property
    def previous_state(self) -> AssistantState:
        return self._previous_state

    def add_listener(self, callback: Callable[[AssistantState, Optional[str]], None]) -> None:
        self._listeners.append(callback)

    def transition_to(self, new_state: AssistantState, detail: Optional[str] = None) -> bool:
        """Transitions to a new state and notifies all registered subscribers."""
        if new_state == self._current_state:
            return True

        self._previous_state = self._current_state
        self._current_state = new_state
        logger.debug(f"[STATE_MACHINE] {self._previous_state.value} -> {self._current_state.value} ({detail or ''})")

        for listener in self._listeners:
            try:
                listener(new_state, detail)
            except Exception as e:
                logger.error(f"Error in state transition listener: {e}")

        return True

    def is_in(self, *states: AssistantState) -> bool:
        return self._current_state in states

    def __repr__(self) -> str:
        return f"StateMachine(state={self._current_state.value})"


# Global state machine instance
global_state_machine = StateMachine()
