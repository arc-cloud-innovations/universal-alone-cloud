import time
from typing import Optional, List, Dict, Any
from app.core.state import AssistantState, StateMachine
from app.utils.helpers import generate_id
from app.utils.logger import get_logger

logger = get_logger("session_manager")


class Session:
    def __init__(self, session_id: str, timeout_seconds: int = 60):
        self.session_id: str = session_id
        self.created_at: float = time.time()
        self.last_activity: float = time.time()
        self.timeout_seconds: int = timeout_seconds
        self.turn_count: int = 0
        self.history: List[Dict[str, Any]] = []

    def touch(self) -> None:
        self.last_activity = time.time()
        self.turn_count += 1

    def is_expired(self) -> bool:
        return (time.time() - self.last_activity) > self.timeout_seconds

    def add_turn(self, role: str, content: str, tool_used: Optional[str] = None) -> None:
        self.touch()
        self.history.append({
            "timestamp": time.time(),
            "role": role,
            "content": content,
            "tool_used": tool_used
        })


class SessionManager:
    """Manages active continuous conversation sessions without repeating the wake phrase."""

    def __init__(self, state_machine: StateMachine, timeout_seconds: int = 60):
        self.state_machine = state_machine
        self.timeout_seconds = timeout_seconds
        self.current_session: Optional[Session] = None

    def start_session(self) -> Session:
        """Starts or resets a continuous session."""
        session_id = generate_id("sess")
        self.current_session = Session(session_id=session_id, timeout_seconds=self.timeout_seconds)
        self.state_machine.transition_to(AssistantState.ACTIVE)
        logger.info(f"Started continuous session {session_id}")
        return self.current_session

    def end_session(self, reason: str = "normal") -> None:
        """Ends the current active session and transitions to IDLE."""
        if self.current_session:
            logger.info(f"Ending session {self.current_session.session_id} (Reason: {reason})")
            self.current_session = None
        if self.state_machine.current_state != AssistantState.IDLE:
            self.state_machine.transition_to(AssistantState.IDLE)

    def trigger_sleep(self) -> str:
        """Processes the sleep command: 'ALONE, go to sleep'."""
        logger.info("Sleep command received. Putting ALONE to sleep.")
        if self.state_machine.current_state != AssistantState.SLEEPING:
            self.state_machine.transition_to(AssistantState.SLEEPING)
        self.end_session(reason="sleep_command")
        return "Goodnight. I am going to sleep."

    def is_session_active(self) -> bool:
        if not self.current_session:
            return False
        if self.current_session.is_expired():
            logger.info("Session expired due to inactivity.")
            self.end_session(reason="timeout")
            return False
        return True

    def get_current_session(self) -> Optional[Session]:
        if self.is_session_active():
            return self.current_session
        return None
