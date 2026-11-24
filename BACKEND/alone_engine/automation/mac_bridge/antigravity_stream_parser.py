"""
ALONE — Antigravity Stream Parser.
Parses NDJSON output events from `agy --input-format stream-json --output-format stream-json`.
Supported events:
- init: Initial agent session info, available tools, working directory
- step_update: Substep progression (user_input, agent_response, tool_call, delta tokens)
- tool: Tool invocation details and parameters
- result: Final completion status, summary response, usage statistics, turn count
"""

import json
import logging
from dataclasses import dataclass, field
from typing import Any, Dict, List, Optional

logger = logging.getLogger("alone_stream_parser")


@dataclass
class AgentInitEvent:
    conversation_id: str
    cwd: str
    tools: List[str] = field(default_factory=list)
    permission_mode: str = "request-review"


@dataclass
class AgentStepUpdateEvent:
    conversation_id: str
    step_index: int
    state: str  # ACTIVE | DONE | ERROR
    step_type: str  # user_input | agent_response | tool_use
    text_delta: Optional[str] = None
    duration_seconds: Optional[float] = None
    usage: Optional[Dict[str, Any]] = None


@dataclass
class AgentResultEvent:
    conversation_id: str
    status: str  # SUCCESS | ERROR | CANCELLED
    response: str
    duration_seconds: float
    num_turns: int
    usage: Optional[Dict[str, Any]] = None


class AntigravityStreamParser:
    """Parses raw lines from agy standard output into typed event objects."""

    @staticmethod
    def parse_line(line: str) -> Optional[Dict[str, Any]]:
        clean = line.strip()
        if not clean or not clean.startswith("{"):
            return None
        try:
            return json.loads(clean)
        except json.JSONDecodeError:
            logger.debug(f"Non-JSON line emitted from agy: {clean}")
            return None

    @classmethod
    def extract_event(cls, line: str) -> Optional[Any]:
        data = cls.parse_line(line)
        if not data:
            return None

        event_type = data.get("event")

        if event_type == "init":
            init_data = data.get("init", {})
            return AgentInitEvent(
                conversation_id=data.get("conversation_id", ""),
                cwd=init_data.get("cwd", ""),
                tools=init_data.get("tools", []),
                permission_mode=init_data.get("permission_mode", "request-review"),
            )

        elif event_type == "step_update":
            step = data.get("step_update", {})
            return AgentStepUpdateEvent(
                conversation_id=step.get("conversation_id", data.get("conversation_id", "")),
                step_index=step.get("step_index", 0),
                state=step.get("state", "ACTIVE"),
                step_type=step.get("step_type", "agent_response"),
                text_delta=step.get("text_delta"),
                duration_seconds=step.get("duration_seconds"),
                usage=step.get("usage"),
            )

        elif event_type == "result":
            res = data.get("result", {})
            return AgentResultEvent(
                conversation_id=res.get("conversation_id", data.get("conversation_id", "")),
                status=res.get("status", "SUCCESS"),
                response=res.get("response", ""),
                duration_seconds=res.get("duration_seconds", 0.0),
                num_turns=res.get("num_turns", 1),
                usage=res.get("usage"),
            )

        return data
