"""
ALONE Core Engine
=================
Unified orchestrator for the private macOS assistant:
  1. Always-running local wake engine coordination
  2. On-demand full conversational sessions
  3. Dynamic AI / LLM intent reasoning & task planning
  4. Security policy validation
  5. Universal UI Control Agent & Device Agent routing
  6. Verification & Text-to-Speech
  7. Subsystem health monitoring & self-healing
"""

import time
from typing import Dict, Any, Optional

from app.core.state_machine import global_state_machine, AssistantState
from app.core.event_bus import global_event_bus, SystemEvents
from app.health.health_monitor import health_monitor
from app.memory.memory_manager import memory_manager
from app.security.action_policy import ActionPolicy, RiskLevel
from app.agents.universal_ui_agent import UniversalUIAgent
from app.agents.macos.device_agent import device_agent
from app.voice.tts import tts_service
from app.utils.logger import get_logger

logger = get_logger("core.engine")


class AloneEngine:
    """Core executive engine for ALONE."""

    def __init__(self):
        self.state_machine = global_state_machine
        self.event_bus = global_event_bus
        self.ui_agent = UniversalUIAgent()
        self.device_agent = device_agent
        self.memory = memory_manager
        self.security_policy = ActionPolicy()
        self._register_subsystems()

    def _register_subsystems(self):
        health_monitor.report_status("ai_core", True, "Mistral LLM Brain Online")
        health_monitor.report_status("universal_ui_agent", True, "Universal UI Control Ready")
        health_monitor.report_status("command_router", True, "Dynamic Command Dispatcher Active")
        health_monitor.report_status("session_manager", True, "Multi-Turn Session Manager Active")

    def wake(self, matched_phrase: str = "Hey ALONE", source: str = "voice") -> Dict[str, Any]:
        """Invoked when local wake detector finds 'Hey ALONE' or global hotkey is pressed."""
        self.state_machine.transition_to(AssistantState.WAKE_DETECTED, detail=f"{source}:{matched_phrase}")
        self.event_bus.emit_sync(SystemEvents.WAKE_DETECTED, phrase=matched_phrase, source=source)

        self.state_machine.transition_to(AssistantState.SESSION_STARTED, detail="Session activated")
        self.event_bus.emit_sync(SystemEvents.SESSION_STARTED, timestamp=time.time())

        self.state_machine.transition_to(AssistantState.LISTENING, detail="Ready for user speech")
        self.event_bus.emit_sync(SystemEvents.LISTENING_STARTED)

        return {
            "status": "activated",
            "state": self.state_machine.current_state.value,
            "phrase": matched_phrase
        }

    def sleep(self) -> Dict[str, Any]:
        """Ends active voice session and returns to background local wake listening."""
        self.state_machine.transition_to(AssistantState.SLEEPING, detail="User requested sleep")
        self.event_bus.emit_sync(SystemEvents.SLEEP_MODE)
        self.event_bus.emit_sync(SystemEvents.SESSION_ENDED)

        time.sleep(0.2)
        self.state_machine.transition_to(AssistantState.WAKE_READY, detail="Monitoring locally for 'Hey ALONE'")
        return {
            "status": "sleeping",
            "state": self.state_machine.current_state.value
        }


# Global engine instance
alone_engine = AloneEngine()
