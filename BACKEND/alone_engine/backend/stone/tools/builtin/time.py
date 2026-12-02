"""Deterministic Time Tool for Stone 2.0 (Section 10, 45).

Provides current local time, date, and timezone conversions using system time APIs.
Eliminates model hallucination for current temporal knowledge.
"""
import time
from datetime import datetime, timezone
from typing import Dict, Any, Optional
from zoneinfo import ZoneInfo
from backend.stone.tools.base import StoneTool
from backend.stone.tools.result import ToolResult
from backend.stone.tools.schemas import ToolPermissionLevel, ActionImpact


class CurrentTimeTool(StoneTool):
    """Deterministic system clock and timezone tool."""

    name = "time.current"
    description = "Get the current local time, date, or time in a specified timezone."
    input_schema = {
        "type": "object",
        "properties": {
            "timezone": {
                "type": "string",
                "description": "Optional timezone name (e.g. 'UTC', 'Asia/Kolkata', 'America/New_York', 'local')"
            },
            "format": {
                "type": "string",
                "description": "Optional strftime format string (default '%Y-%m-%d %H:%M:%S %Z')"
            }
        },
        "required": [],
        "additionalProperties": False
    }
    output_schema = {
        "type": "object",
        "properties": {
            "timestamp": {"type": "number"},
            "iso": {"type": "string"},
            "date": {"type": "string"},
            "time": {"type": "string"},
            "timezone": {"type": "string"},
            "formatted": {"type": "string"}
        }
    }
    permission_level = ToolPermissionLevel.READ_ONLY
    impact = ActionImpact.SAFE
    requires_confirmation = False

    async def execute(self, arguments: Dict[str, Any], context: Optional[Any] = None) -> ToolResult:
        start_t = time.perf_counter()
        tz_name = (arguments.get("timezone") or "local").strip()
        custom_fmt = arguments.get("format") or "%Y-%m-%d %H:%M:%S %Z"

        try:
            if tz_name.lower() in ("local", "system", ""):
                dt = datetime.now().astimezone()
            elif tz_name.upper() == "UTC":
                dt = datetime.now(timezone.utc)
            else:
                try:
                    tz = ZoneInfo(tz_name)
                    dt = datetime.now(tz)
                except Exception:
                    # Fallback to local time with warning
                    dt = datetime.now().astimezone()

            formatted = dt.strftime(custom_fmt)
            duration = int((time.perf_counter() - start_t) * 1000)

            return ToolResult.success_result(
                tool=self.name,
                result={
                    "timestamp": dt.timestamp(),
                    "iso": dt.isoformat(),
                    "date": dt.strftime("%Y-%m-%d"),
                    "time": dt.strftime("%H:%M:%S"),
                    "day_of_week": dt.strftime("%A"),
                    "timezone": str(dt.tzinfo),
                    "formatted": formatted
                },
                duration_ms=duration
            )
        except Exception as e:
            duration = int((time.perf_counter() - start_t) * 1000)
            return ToolResult.failure_result(
                tool=self.name,
                code="TIME_ERROR",
                message=f"Failed to retrieve current time: {str(e)}",
                duration_ms=duration
            )
