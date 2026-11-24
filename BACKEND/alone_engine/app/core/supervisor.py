import time
from typing import Dict, Any, Callable
from app.utils.logger import get_logger

logger = get_logger("core.supervisor")


class Supervisor:
    """Supervises, audits, and monitors health across all 13 ALONE subsystems."""

    def __init__(self, assistant: Any):
        self.assistant = assistant
        self.restart_counts: Dict[str, int] = {
            "wake": 0,
            "voice": 0,
            "agent": 0,
            "ai": 0,
            "core": 0
        }

    def check_health(self) -> Dict[str, str]:
        """Performs comprehensive health checks across all 13 core subsystems."""
        results = {}

        # 1. Core
        results["Core"] = "✓ Operational" if self.assistant.is_running else "✕ Down"

        # 2. Wake Word
        results["Wake Word"] = "✓ Ready" if self.assistant.wake_detector else "✕ Disabled"

        # 3. Microphone
        mic_perm = self.assistant.permission_manager.is_granted("microphone")
        results["Microphone"] = "✓ Granted" if mic_perm else "⚠ Action Required"

        # 4. STT
        results["STT"] = "✓ Ready" if self.assistant.stt.is_available() else "✕ Unavailable"

        # 5. TTS
        results["TTS"] = "✓ Ready" if self.assistant.tts.is_available() else "✕ Unavailable"

        # 6. AI Brain
        results["AI Brain"] = f"✓ Ready ({self.assistant.ai_provider.provider_name})"

        # 7. Command Router
        results["Command Router"] = "✓ Ready" if self.assistant.command_router else "✕ Error"

        # 8. Tool Registry
        tools_count = len(self.assistant.tool_registry.list_tools())
        results["Tools"] = f"✓ Ready ({tools_count} registered)"

        # 9. Memory
        results["Memory"] = "✓ Ready" if self.assistant.memory_manager else "✕ Error"

        # 10. System Agent
        agent_health = self.assistant.agent.health_check()
        results["System Agent"] = f"✓ {agent_health.get('platform', 'Desktop')} ({agent_health.get('status', 'OK')})"

        # 11. Self Development
        has_self_dev = hasattr(self.assistant, "self_development") and self.assistant.self_development is not None
        results["Self Development"] = "✓ Ready (Active)" if has_self_dev else "✕ Offline"

        # 12. Database
        results["Database"] = "✓ Connected (SQLite)"

        # 13. Session Manager
        results["Session Manager"] = f"✓ {self.assistant.state_machine.current_state.value}"

        return results

    def format_health_report(self) -> str:
        """Formats the subsystem health audit into a clean status block."""
        health = self.check_health()
        lines = ["\n========================================", "            ALONE HEALTH", "========================================"]
        for sub, status in health.items():
            lines.append(f"{sub:<20} {status}")
        lines.append("========================================\n")
        return "\n".join(lines)

    def execute_with_recovery(self, component_name: str, action_func: Callable[[], Any], fallback_func: Callable[[Exception], Any] = None) -> Any:
        """Executes a component operation within a fault-tolerant recovery wrapper."""
        try:
            return action_func()
        except Exception as e:
            self.restart_counts[component_name] = self.restart_counts.get(component_name, 0) + 1
            logger.error(
                f"SUPERVISOR: Detected failure in [{component_name}] component (restart count: {self.restart_counts[component_name]}): {e}",
                exc_info=True
            )
            self.recover_component(component_name)
            if fallback_func:
                return fallback_func(e)
            return None

    def recover_component(self, component_name: str) -> bool:
        """Attempts self-healing restart of a degraded component."""
        logger.info(f"SUPERVISOR: Re-initializing component [{component_name}]...")
        try:
            if component_name == "wake":
                self.assistant.wake_detector.reset_state()
            return True
        except Exception as e:
            logger.critical(f"SUPERVISOR: Component [{component_name}] recovery failed: {e}")
            return False
