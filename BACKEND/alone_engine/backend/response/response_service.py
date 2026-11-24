"""Response Service for ALONE.
Provides structured response synthesis for Android ALONE chat,
voice generation, and push notification triggers.
"""

from typing import Dict, Any, Optional
from .response_formatter import ResponseFormatter


class ResponseService:
    """Delivers task results in chat and voice formats."""

    def __init__(self):
        self.formatter = ResponseFormatter()

    def build_response(self, task_data: Dict[str, Any], result_data: Optional[Dict[str, Any]] = None) -> Dict[str, Any]:
        res = result_data or task_data.get("result_summary") or {}
        chat_markdown = self.formatter.format_chat_card(res)
        voice_script = self.formatter.format_voice_script(res)

        return {
            "task_id": task_data.get("id"),
            "status": task_data.get("status"),
            "chat_markdown": chat_markdown,
            "voice_script": voice_script,
            "result": res
        }


_response_service_instance: Optional[ResponseService] = None


def get_response_service() -> ResponseService:
    global _response_service_instance
    if _response_service_instance is None:
        _response_service_instance = ResponseService()
    return _response_service_instance

