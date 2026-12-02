"""
ALONE Session & State Machine Controller
========================================
Manages the global assistant state machine and continuous multi-turn sessions:
  - System States: BACKGROUND, READY, WAKE_DETECTED, ACTIVATING, LISTENING,
    THINKING, OBSERVING, PLANNING, WORKING, VERIFYING, SPEAKING, COMPLETE, IDLE, SLEEP
  - Active session tracking: allows consecutive commands WITHOUT repeating 'Hey ALONE'
  - Configurable inactivity timeout (default 30s)
  - Explicit sleep/stop command resolution
"""

import time
import uuid
import threading
from enum import Enum
from typing import List, Dict, Any, Optional, Callable


class AssistantSystemState(str, Enum):
    BACKGROUND = "BACKGROUND"
    READY = "READY"
    WAKE_DETECTED = "WAKE_DETECTED"
    ACTIVATING = "ACTIVATING"
    LISTENING = "LISTENING"
    THINKING = "THINKING"
    OBSERVING = "OBSERVING"
    PLANNING = "PLANNING"
    WORKING = "WORKING"
    VERIFYING = "VERIFYING"
    SPEAKING = "SPEAKING"
    COMPLETE = "COMPLETE"
    IDLE = "IDLE"
    SLEEP = "SLEEP"
    ERROR = "ERROR"


class ConversationSession:
    """Represents a single active continuous interaction session."""

    def __init__(self, session_id: str, timeout_seconds: int = 30):
        self.session_id = session_id
        self.created_at = time.time()
        self.last_activity = time.time()
        self.timeout_seconds = timeout_seconds
        self.turn_count = 0
        self.turns: List[Dict[str, Any]] = []

    def touch(self):
        """Updates last activity timestamp to prevent timeout during active engagement."""
        self.last_activity = time.time()
        self.turn_count += 1

    def is_expired(self) -> bool:
        """Evaluates whether session has lapsed due to user inactivity."""
        return (time.time() - self.last_activity) > self.timeout_seconds

    def add_turn(self, role: str, content: str, target_app: Optional[str] = None):
        self.touch()
        self.turns.append({
            "timestamp": time.time(),
            "role": role,
            "content": content,
            "target_app": target_app
        })

    def to_dict(self) -> Dict[str, Any]:
        """Serializes session state to JSON-safe dictionary."""
        return {
            "session_id": self.session_id,
            "created_at": self.created_at,
            "last_activity": self.last_activity,
            "timeout_seconds": self.timeout_seconds,
            "turn_count": self.turn_count,
            "is_expired": self.is_expired(),
            "turns": self.turns
        }


class SessionController:
    """Coordinates state transitions, continuous sessions, and timeout auto-idling."""

    def __init__(self, default_timeout: int = 30):
        self.state = AssistantSystemState.IDLE
        self.current_session: Optional[ConversationSession] = None
        self.timeout_seconds = default_timeout
        self.listeners: List[Callable[[AssistantSystemState, Optional[str]], None]] = []
        self._lock = threading.RLock()

    def add_listener(self, callback: Callable[[AssistantSystemState, Optional[str]], None]):
        """Registers a listener to be notified on every state transition."""
        self.listeners.append(callback)

    def transition_to(self, new_state: AssistantSystemState, detail: Optional[str] = None):
        """Transitions the assistant state machine and notifies all subscribers."""
        with self._lock:
            self.state = new_state
            if self.current_session:
                self.current_session.touch()

        # Notify outside lock to prevent deadlocks
        for listener in self.listeners:
            try:
                listener(new_state, detail)
            except Exception:
                pass

    def activate_wake(
        self,
        matched_phrase: str = "Hey ALONE",
        source: str = "voice",
        initial_context: Optional[Dict[str, Any]] = None
    ) -> ConversationSession:
        """Invoked when wake word ('Hey ALONE') or global hotkey is detected."""
        with self._lock:
            self.transition_to(AssistantSystemState.WAKE_DETECTED, detail=f"{source}:{matched_phrase}")
            session_id = f"sess_{uuid.uuid4().hex[:8]}"
            self.current_session = ConversationSession(session_id, timeout_seconds=self.timeout_seconds)
            self.transition_to(AssistantSystemState.LISTENING, detail="Listening for user command")
            return self.current_session

    def process_turn_start(self, user_command: str, active_app: str = "Desktop"):
        """Called when a command begins processing."""
        if not self.is_session_active():
            self.activate_wake()

        if self.current_session:
            self.current_session.add_turn("user", user_command, target_app=active_app)

    def process_turn_complete(self, assistant_response: str):
        """Called when assistant completes response."""
        if self.current_session:
            self.current_session.add_turn("assistant", assistant_response)
        self.transition_to(AssistantSystemState.IDLE)

    def trigger_sleep(self, reason: str = "user_command") -> str:
        """Ends active session on 'ALONE, go to sleep' or 'stop'."""
        with self._lock:
            self.current_session = None
            self.transition_to(AssistantSystemState.SLEEP, detail=reason)
            self.transition_to(AssistantSystemState.IDLE)
        return "Goodnight. ALONE is standing by in the background."

    def is_session_active(self) -> bool:
        """Returns True if the user is in an unexpired multi-turn session."""
        with self._lock:
            if not self.current_session:
                return False
            if self.current_session.is_expired():
                self.current_session = None
                self.state = AssistantSystemState.IDLE
                return False
            return True

    def get_state_info(self) -> Dict[str, Any]:
        """Returns full state telemetry for clients and HUDs."""
        with self._lock:
            active = self.is_session_active()
            turns = self.current_session.turn_count if self.current_session else 0
            session_id = self.current_session.session_id if self.current_session else None
            remaining = (
                max(0, int(self.current_session.timeout_seconds - (time.time() - self.current_session.last_activity)))
                if self.current_session else 0
            )

        return {
            "state": self.state.value,
            "session_active": active,
            "session_id": session_id,
            "turn_count": turns,
            "timeout_seconds": self.timeout_seconds,
            "remaining_seconds": remaining
        }



# Global session controller singleton
session_controller = SessionController()
