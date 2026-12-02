from typing import Callable, Optional
from app.wake.detector import WakeDetector
from app.utils.logger import get_logger

logger = get_logger("wake.wake_manager")


class WakeManager:
    """Coordinates background wake detection and triggers active assistant state."""

    def __init__(self, detector: WakeDetector, on_wake_callback: Optional[Callable[[], None]] = None):
        self.detector = detector
        self.on_wake_callback = on_wake_callback
        self._is_listening = False

    def check_text_trigger(self, text: str) -> bool:
        """Checks if user input contains the wake phrase and triggers callback."""
        if self.detector.detect_in_text(text):
            logger.info(f"Wake phrase '{self.detector.wake_phrase}' detected!")
            if self.on_wake_callback:
                self.on_wake_callback()
            return True
        return False

    def start_background_listener(self) -> None:
        self._is_listening = True
        logger.info(f"Wake manager listening in background for '{self.detector.wake_phrase}'...")

    def stop_background_listener(self) -> None:
        self._is_listening = False
        logger.info("Wake manager stopped.")
