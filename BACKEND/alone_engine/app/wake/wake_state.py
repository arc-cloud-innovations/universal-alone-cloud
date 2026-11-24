from enum import Enum
from pydantic import BaseModel


class WakeStatus(str, Enum):
    IDLE = "IDLE"
    LISTENING = "LISTENING"
    DETECTED = "DETECTED"
    DISABLED = "DISABLED"
    ERROR = "ERROR"


class WakeState(BaseModel):
    status: WakeStatus = WakeStatus.IDLE
    wake_phrase: str = "Hey ALONE"
    detections_count: int = 0
    last_detected_at: float = 0.0
    error_message: str = ""
