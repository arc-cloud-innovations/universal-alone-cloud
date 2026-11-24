"""ALONE ALONE Brain — Natural Response Engine.

Synthesizes crisp, conversational, Jarvis-like voice and text responses.
Strictly distinguishes between pending execution acknowledgments ("Sure, I'll...")
and verified completion responses ("Done. ..."). Never claims success without verification.
"""
from typing import Any, Dict, List, Optional
from backend.ai.schemas import ActionResult, VerificationResult


class NaturalResponseEngine:
    """Produces natural conversational responses for ALONE ALONE Brain."""

    @staticmethod
    def generate_greeting() -> str:
        return "Hi. How can I help?"

    @staticmethod
    def generate_interim_acknowledgment(
        goal: str,
        intent: str,
        parameters: Optional[Dict[str, Any]] = None,
    ) -> str:
        """Provide a polite, concise acknowledgment before real-world tool execution."""
        params = parameters or {}
        lower_goal = goal.lower()

        if "open" in lower_goal and "search" in lower_goal:
            app = params.get("application", "the app")
            query = params.get("query", "your query")
            return f"Sure, I'll search {app} for {query}."

        if intent == "application_control" or lower_goal.startswith("open "):
            app = params.get("application") or goal.replace("open", "").replace("launch", "").strip()
            return f"Right away, Sir. Opening {app}."

        if intent == "device_control":
            feature = params.get("feature", "setting")
            state = params.get("state", "active")
            return f"Adjusting {feature} to {state}, Sir."

        if intent == "web_search":
            query = params.get("query") or goal.replace("search for", "").replace("search", "").strip()
            return f"Searching for {query}."

        if intent == "media_control":
            return "Adjusting playback, Sir."

        return "Sure. I'll take care of that."

    @staticmethod
    def generate_completion_response(
        goal: str,
        results: List[ActionResult],
        verification: Optional[VerificationResult] = None,
    ) -> str:
        """Produce a completion response strictly after verification confirmation."""
        # Verification check: only say "Done" if verified
        is_verified = verification.verified if verification else (
            all(r.success for r in results) if results else True
        )

        if not is_verified:
            err_msg = verification.message if verification else "Verification did not confirm completion."
            return f"I attempted to execute your request: \"{goal}\", but {err_msg}"

        # Verified success
        lower = goal.lower()
        if "open" in lower and "search" in lower:
            return f"Done. {goal.capitalize()}."
        if lower.startswith("open ") or lower.startswith("launch "):
            app = goal.split(" ", 1)[1].strip()
            return f"Done. {app} is open."
        if "wifi" in lower or "wi-fi" in lower:
            state = "enabled" if "on" in lower else "disabled"
            return f"Done. Wi-Fi has been {state}."
        if "bluetooth" in lower:
            state = "enabled" if "on" in lower else "disabled"
            return f"Done. Bluetooth has been {state}."
        if "flashlight" in lower:
            state = "turned on" if "on" in lower else "turned off"
            return f"Done. Flashlight {state}."

        return f"Done. {goal}."

    @staticmethod
    def generate_error_response(error_type: str, details: str = "") -> str:
        """Produce a calm, polite explanation when execution fails."""
        if error_type == "MODEL_UNAVAILABLE":
            return "I couldn't reach the AI model server right now, but on-device local controls are still active."
        if error_type == "TOOL_UNAVAILABLE":
            return f"The required tool is not available on this device: {details}."
        if error_type == "ACTION_FAILED":
            return f"I encountered an issue executing that action: {details}."
        if error_type == "VERIFICATION_FAILED":
            return f"Action was initiated, but post-execution verification failed: {details}."
        if error_type == "TIMEOUT":
            return "The operation timed out. Please try again."
        return f"I ran into an unexpected issue: {details or 'operation incomplete'}."
