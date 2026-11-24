"""
ALONE — Response Generator
Synthesizes crisp, natural language spoken and visual responses for completed tasks and inquiries.
"""

from typing import Dict, Any, Optional
from app.ai.schemas import TaskPlan, ExecutionResult
from app.ai.stone_client import get_stone_client
from app.utils.logger import get_logger

logger = get_logger("ai.response_generator")

class ResponseGenerator:
    """Generates concise, human-natural responses suitable for both audio TTS and display."""

    def __init__(self):
        self.client = get_stone_client()

    def generate_task_response(
        self,
        user_request: str,
        plan: TaskPlan,
        results: Dict[str, Any],
        success: bool
    ) -> str:
        """Generates a concise completion response."""
        if not success:
            err = results.get("error", "An unexpected error occurred.")
            return f"I couldn't finish that: {err}"

        # Fast heuristic responses for standard user commands
        req_lower = user_request.lower().strip()
        actions = plan.actions

        if any(a.type.value == "OPEN_APPLICATION" for a in actions):
            target = next((a.target for a in actions if a.type.value == "OPEN_APPLICATION"), "The application")
            return f"{target} is open."

        if any(a.type.value == "CLOSE_APPLICATION" for a in actions):
            target = next((a.target for a in actions if a.type.value == "CLOSE_APPLICATION"), "The application")
            return f"Closed {target}."

        if any(a.type.value == "TAKE_SCREENSHOT" for a in actions):
            return "Screenshot captured to your Desktop."

        if any(a.type.value == "GET_BATTERY" for a in actions):
            battery_info = results.get("battery", results.get("data", {}))
            level = battery_info.get("percent", battery_info.get("level", 100))
            return f"Your battery is at {level}%."

        if any(a.type.value == "GET_NETWORK_STATUS" for a in actions):
            net = results.get("network", results.get("data", {}))
            ssid = net.get("ssid", "Wi-Fi")
            return f"Connected to {ssid}."

        if any(a.type.value in ("SET_VOLUME", "MUTE", "UNMUTE") for a in actions):
            return "Volume updated."

        if any(a.type.value == "CREATE_FOLDER" for a in actions):
            folder = next((a.target for a in actions if a.type.value == "CREATE_FOLDER"), "the folder")
            return f"Done. Created {folder}."

        # If data is present in results (e.g. search query or info request), produce a natural answer
        summary = results.get("summary") or results.get("result")
        if summary:
            return str(summary)

        # Fallback to LLM for rich explanations
        try:
            prompt = (
                f"Give a brief, natural 1-sentence confirmation that this task succeeded:\n"
                f"User request: {user_request}\n"
                f"Execution details: {results}"
            )
            resp = self.client.complete(prompt, temperature=0.3, max_tokens=50)
            if resp and len(resp.strip()) > 0:
                return resp.strip()
        except Exception as e:
            logger.debug(f"ResponseGenerator LLM completion error: {e}")

        return "Done."

    def generate_clarification(self, question: str, options: Optional[list] = None) -> str:
        """Formats a clarification question to the user."""
        if options:
            opts = ", ".join([str(o) for o in options])
            return f"{question} ({opts})"
        return question
