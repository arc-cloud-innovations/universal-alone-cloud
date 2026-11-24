"""Wave State Machine for ALONE Live Voice Wave.

Defines all visual states for the animated wave interface and provides
automatic mapping from ALONE's AssistantState.
"""

from enum import Enum
from typing import Dict, Optional
from app.core.state import AssistantState


class WaveState(str, Enum):
    IDLE = "IDLE"
    LISTENING = "LISTENING"
    THINKING = "THINKING"
    WORKING = "WORKING"
    SPEAKING = "SPEAKING"
    WAITING = "WAITING"
    COMPLETE = "COMPLETE"
    SLEEPING = "SLEEPING"
    ERROR = "ERROR"
    UPDATING = "UPDATING"
    VERIFYING = "VERIFYING"
    ROLLING_BACK = "ROLLING_BACK"


# Map AssistantState into corresponding WaveState
ASSISTANT_TO_WAVE_MAP: Dict[AssistantState, WaveState] = {
    AssistantState.IDLE: WaveState.IDLE,
    AssistantState.ACTIVE: WaveState.LISTENING,
    AssistantState.LISTENING: WaveState.LISTENING,
    AssistantState.THINKING: WaveState.THINKING,
    AssistantState.EXECUTING: WaveState.WORKING,
    AssistantState.VERIFYING: WaveState.VERIFYING,
    AssistantState.RESPONDING: WaveState.SPEAKING,
    AssistantState.SLEEPING: WaveState.SLEEPING,
    AssistantState.ERROR: WaveState.ERROR,
}


def map_assistant_state_to_wave(state: AssistantState) -> WaveState:
    """Translates an AssistantState into a visual WaveState."""
    return ASSISTANT_TO_WAVE_MAP.get(state, WaveState.IDLE)
