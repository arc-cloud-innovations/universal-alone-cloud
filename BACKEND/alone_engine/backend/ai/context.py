"""ALONE ALONE Brain — Context Management & State Boundary.

Manages conversation history (bounded), active goals, reference resolution,
and structured device context from the Android agent layer. Enforces strict
boundaries between KNOWN DEVICE STATE and MODEL KNOWLEDGE.
"""
import time
from dataclasses import dataclass, field
from typing import Any, Dict, List, Optional


@dataclass
class DeviceContext:
    """Structured telemetry supplied by the Android device agent."""
    battery_level: Optional[int] = None
    battery_charging: Optional[bool] = None
    network_state: Optional[str] = None  # e.g., "WIFI", "CELLULAR", "DISCONNECTED"
    installed_applications: List[str] = field(default_factory=list)
    current_application: Optional[str] = None
    current_screen: Optional[str] = None
    accessibility_state: Optional[str] = None
    notification_state: Optional[str] = None
    device_model: Optional[str] = None

    def has_battery(self) -> bool:
        return self.battery_level is not None

    def has_network(self) -> bool:
        return self.network_state is not None

    def is_app_installed(self, app_name: str) -> bool:
        target = app_name.strip().lower()
        return any(target in app.lower() for app in self.installed_applications)

    def to_summary(self) -> str:
        """Format known metrics into a concise string for LLM prompting."""
        items = []
        if self.battery_level is not None:
            charge_str = " (charging)" if self.battery_charging else ""
            items.append(f"Battery: {self.battery_level}%{charge_str}")
        if self.network_state:
            items.append(f"Network: {self.network_state}")
        if self.current_application:
            items.append(f"Foreground App: {self.current_application}")
        if self.current_screen:
            items.append(f"Current Screen: {self.current_screen}")
        if self.installed_applications:
            items.append(f"Installed Apps Sample: {', '.join(self.installed_applications[:10])}")
        return "; ".join(items) if items else "No device telemetry currently provided."


@dataclass
class ConversationTurn:
    """A single turn in the bounded conversation context."""
    role: str  # "user" or "assistant"
    content: str
    intent: Optional[str] = None
    timestamp: float = field(default_factory=time.time)


@dataclass
class ConversationContext:
    """Bounded conversation history and entity resolution."""
    turns: List[ConversationTurn] = field(default_factory=list)
    max_turns: int = 10  # Bounded to avoid unbounded prompt growth
    last_subject: Optional[str] = None
    last_app: Optional[str] = None

    def add_turn(self, role: str, content: str, intent: Optional[str] = None) -> None:
        """Record a conversation turn and update heuristic subject references."""
        self.turns.append(ConversationTurn(role=role, content=content, intent=intent))
        if len(self.turns) > self.max_turns:
            self.turns = self.turns[-self.max_turns:]

        # Track recent subjects for reference resolution
        lower = content.lower()
        if "python" in lower:
            self.last_subject = "Python"
        elif "quantum" in lower:
            self.last_subject = "quantum computing"
        elif "youtube" in lower:
            self.last_app = "YouTube"
        elif "whatsapp" in lower:
            self.last_app = "WhatsApp"

    def resolve_reference(self, user_input: str) -> Optional[str]:
        """Resolve pronouns or referential follow-up requests."""
        lower = user_input.lower().strip()
        # Follow-up triggers: "give me the best resources", "what did I ask before?", "do the same thing"
        if ("resources" in lower or "tell me more" in lower or "what about that" in lower) and self.last_subject:
            return f"{user_input} regarding {self.last_subject}"
        if ("open it" in lower or "launch it" in lower) and self.last_app:
            return f"Open {self.last_app}"
        return None

    def to_history_prompt(self) -> str:
        """Format bounded history for model prompt."""
        if not self.turns:
            return "No previous conversation turns."
        lines = []
        for t in self.turns[-6:]:  # Keep immediate last turns in prompt
            prefix = "User" if t.role == "user" else "ALONE"
            lines.append(f"{prefix}: {t.content}")
        return "\n".join(lines)


class ContextManager:
    """Coordinates conversation memory and device telemetry."""

    def __init__(
        self,
        device_context: Optional[DeviceContext] = None,
        conversation_context: Optional[ConversationContext] = None,
    ):
        self.device = device_context or DeviceContext()
        self.conversation = conversation_context or ConversationContext()

    def update_device_context(self, context: DeviceContext) -> None:
        self.device = context

    def record_user_turn(self, user_input: str) -> None:
        self.conversation.add_turn(role="user", content=user_input)

    def record_assistant_turn(self, response: str, intent: Optional[str] = None) -> None:
        self.conversation.add_turn(role="assistant", content=response, intent=intent)

    def get_known_battery_level(self) -> Optional[int]:
        """Strict accessor ensuring unknown metrics return None rather than a guess."""
        return self.device.battery_level

    def build_prompt_context(self) -> Dict[str, str]:
        """Produce sanitized context dictionaries for model prompting."""
        return {
            "conversation_context": self.conversation.to_history_prompt(),
            "device_context": self.device.to_summary(),
        }
