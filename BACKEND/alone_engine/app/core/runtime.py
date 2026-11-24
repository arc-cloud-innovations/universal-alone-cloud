import time
import sys
import threading
from typing import Optional, Callable, Any, TYPE_CHECKING
from app.core.state import AssistantState
from app.utils.logger import get_logger

if TYPE_CHECKING:
    from app.core.assistant import Assistant

logger = get_logger("core.runtime")


class PersistentRuntime:
    """Long-running daemon loop that persists indefinitely until an explicit SIGINT/stop signal."""

    def __init__(self, assistant: Any):
        self.assistant = assistant
        self.is_running = False
        self._stop_event = threading.Event()

    def start(self, mode: str = "voice", input_source: Optional[Callable[[], Optional[str]]] = None) -> None:
        """Starts the persistent runtime service loop."""
        self.is_running = True
        self._stop_event.clear()
        logger.info(f"ALONE persistent runtime started (mode: {mode}). Running continuously.")

        while self.is_running and not self._stop_event.is_set():
            try:
                current_state = self.assistant.state_machine.current_state

                # 1. State == IDLE: Waiting for wake word
                if current_state == AssistantState.IDLE or not self.assistant.session_manager.is_session_active():
                    if input_source:
                        line = input_source()
                        if line is None:
                            time.sleep(0.1)
                            continue

                        # Check wake word
                        if self.assistant.wake_detector.detect_in_text(line):
                            self.assistant._on_wake_detected()
                        else:
                            self.assistant.handle_user_input(line)
                    else:
                        time.sleep(0.5)

                # 2. State == ACTIVE or LISTENING: Process commands
                elif self.assistant.session_manager.is_session_active():
                    if input_source:
                        line = input_source()
                        if line is not None and line.strip():
                            self.assistant.handle_user_input(line)
                    else:
                        time.sleep(0.2)

            except KeyboardInterrupt:
                logger.info("KeyboardInterrupt received in runtime loop.")
                self.stop()
                break
            except Exception as e:
                logger.error(f"Runtime error intercepted by Supervisor: {e}", exc_info=True)
                self.assistant.supervisor.recover_component("core")
                time.sleep(0.5)

    def stop(self) -> None:
        """Explicitly stops the persistent service."""
        logger.info("Stopping persistent ALONE runtime...")
        self.is_running = False
        self._stop_event.set()
        self.assistant.session_manager.end_session(reason="runtime_stop")
