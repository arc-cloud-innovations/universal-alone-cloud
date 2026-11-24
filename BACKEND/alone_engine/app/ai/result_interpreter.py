"""
ALONE — Result Interpreter
Translates raw tool and action execution outputs into concise, human-understandable summaries.
"""

from typing import Dict, Any, Optional
from app.ai.schemas import ExecutionResult, PrimitiveAction
from app.ai.stone_client import get_stone_client
from app.utils.logger import get_logger

logger = get_logger("ai.result_interpreter")

class ResultInterpreter:
    """Interprets raw action and tool execution outputs into natural language observations."""

    def __init__(self):
        self.client = get_stone_client()

    def interpret(self, action: PrimitiveAction, result: ExecutionResult, context: Optional[Dict[str, Any]] = None) -> str:
        """Translates the result of an action into a clear natural language description."""
        if not result.success:
            err = result.error or "Unknown error"
            return f"Action '{action.type.value}' failed: {err}"

        # Fast heuristic interpretation for standard operations
        act_type = action.type.value
        data = result.data or {}

        if act_type == "OPEN_APPLICATION":
            app_name = action.target or data.get("app_name") or "Application"
            return f"{app_name} is now open and active."

        elif act_type == "CLOSE_APPLICATION":
            app_name = action.target or "Application"
            return f"{app_name} has been closed."

        elif act_type == "OPEN_URL":
            return f"Navigated to {action.target or 'URL'}."

        elif act_type == "GET_BATTERY":
            pct = data.get("percent", data.get("level", "unknown"))
            charging = "charging" if data.get("charging") or data.get("is_charging") else "on battery"
            return f"Battery is at {pct}% ({charging})."

        elif act_type == "GET_NETWORK_STATUS":
            connected = data.get("connected", True)
            ssid = data.get("ssid", "Wi-Fi")
            status = f"connected to {ssid}" if connected else "disconnected"
            return f"Network is {status}."

        elif act_type == "GET_SYSTEM_INFO":
            cpu = data.get("cpu_percent", data.get("cpu", "normal"))
            mem = data.get("memory_percent", data.get("memory", "normal"))
            return f"CPU usage is {cpu}% and memory usage is {mem}%."

        elif act_type == "TAKE_SCREENSHOT":
            path = data.get("path", "Desktop")
            return f"Screenshot captured successfully: {path}."

        elif act_type in ("SET_VOLUME", "MUTE", "UNMUTE"):
            vol = action.parameters.get("level", data.get("volume", ""))
            return f"Volume set to {vol}%." if vol != "" else "Audio settings updated."

        elif act_type in ("CREATE_FOLDER", "CREATE_FILE"):
            return f"Created {action.target or 'item'} successfully."

        elif act_type in ("SEARCH_FILES", "FIND"):
            items = data.get("results", data.get("items", []))
            count = len(items) if isinstance(items, list) else 1
            return f"Found {count} matching items for '{action.target}'."

        # Fallback to LLM interpretation for complex/custom results if LLM available
        if data and len(data) > 0:
            try:
                prompt = (
                    f"Explain this action result in one concise, natural sentence to the user:\n"
                    f"Action: {act_type}\nTarget: {action.target}\nData: {data}"
                )
                res = self.client.complete(prompt, temperature=0.2, max_tokens=60)
                if res and len(res.strip()) > 0:
                    return res.strip()
            except Exception as e:
                logger.debug(f"LLM interpretation fallback error: {e}")

        return f"Completed {act_type} successfully."
