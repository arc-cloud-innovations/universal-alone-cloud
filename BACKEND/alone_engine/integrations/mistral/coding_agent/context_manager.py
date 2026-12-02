"""
Context Engineering, Project Rules Loader (MISTRAL.md), Context Trimming Node,
and Successful Trajectory Logger (for future Unsloth/LoRA fine-tuning).
"""

from __future__ import annotations

import json
import time
from collections.abc import Sequence
from pathlib import Path
from typing import Any

from langchain_core.messages import BaseMessage, HumanMessage, ToolMessage


def load_project_context(repo_root: str | Path) -> str:
    """Reads MISTRAL.md from the repository root (or parents) to ground Mistral in repo conventions."""
    root = Path(repo_root).resolve()
    candidates = [root / "MISTRAL.md", root.parent / "MISTRAL.md", root.parent.parent / "MISTRAL.md"]
    for candidate in candidates:
        if candidate.is_file():
            content = candidate.read_text(encoding="utf-8", errors="replace").strip()
            if content:
                return f"\n\n# PROJECT CONTEXT ({candidate.name})\n{content[:6000]}"
    return ""


def trim_agent_context(
    messages: Sequence[BaseMessage],
    max_recent_messages: int = 12,
    max_old_tool_chars: int = 240,
) -> list[BaseMessage]:
    """
    Protects Mistral's context window during long debugging/verification cycles:
    - Always keeps the initial user task message verbatim.
    - Keeps the most recent `max_recent_messages` turns untouched.
    - Compresses older verbose ToolMessage outputs down to concise summaries.
    """
    msg_list = list(messages)
    if len(msg_list) <= max_recent_messages + 1:
        return msg_list

    cutoff = len(msg_list) - max_recent_messages
    trimmed: list[BaseMessage] = []

    for idx, msg in enumerate(msg_list):
        if idx == 0 or idx >= cutoff:
            trimmed.append(msg)
            continue

        if isinstance(msg, ToolMessage):
            raw = str(msg.content or "")
            if len(raw) > max_old_tool_chars:
                first_line = raw.splitlines()[0] if raw.splitlines() else ""
                compact = (
                    f"[Trimmed old tool output ({len(raw)} chars) | "
                    f"Preview: {first_line[:140]} ...]"
                )
                trimmed.append(
                    ToolMessage(
                        content=compact,
                        tool_call_id=msg.tool_call_id,
                        name=msg.name,
                    )
                )
            else:
                trimmed.append(msg)
        else:
            trimmed.append(msg)

    return trimmed


class TrajectoryLogger:
    """
    Persists successful (Task -> Tool Calls -> Passing Verification) traces as JSONL
    so ALONE can fine-tune Devstral/Codestral checkpoints on real repo trajectories.
    """

    def __init__(self, log_path: str | Path | None = None):
        default_path = (
            Path(__file__).resolve().parents[3] / "datasets" / "mistral_trajectories.jsonl"
        )
        self.log_path = Path(log_path) if log_path else default_path

    def record(
        self,
        task: str,
        model: str,
        messages: Sequence[BaseMessage],
        verified: bool,
    ) -> Path:
        self.log_path.parent.mkdir(parents=True, exist_ok=True)
        serialized: list[dict[str, Any]] = []
        for m in messages:
            entry: dict[str, Any] = {
                "type": m.__class__.__name__,
                "content": str(m.content or "")[:4000],
            }
            tool_calls = getattr(m, "tool_calls", None)
            if tool_calls:
                entry["tool_calls"] = tool_calls
            if isinstance(m, HumanMessage):
                entry["role"] = "user"
            serialized.append(entry)

        record = {
            "timestamp": int(time.time()),
            "model": model,
            "verified": verified,
            "task": task,
            "turns": len(serialized),
            "trajectory": serialized,
        }
        with open(self.log_path, "a", encoding="utf-8") as f:
            f.write(json.dumps(record, ensure_ascii=False) + "\n")
        return self.log_path
