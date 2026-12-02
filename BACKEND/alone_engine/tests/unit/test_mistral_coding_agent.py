"""
Comprehensive automated verification suite for the upgraded ALONE Mistral
Autonomous Coding & Reasoning Agent (LangGraph cyclic workflow, surgical diffing,
AST outline, ripgrep/fallback search, Ruff verification gate, context trimming,
MISTRAL.md loader, and trajectory logging).
"""

from __future__ import annotations

import json
import sys
from pathlib import Path
from typing import Any

import pytest
from langchain_core.messages import AIMessage, BaseMessage, ToolMessage

# Ensure BACKEND/alone_engine is importable
ENGINE_ROOT = Path(__file__).resolve().parents[2]
if str(ENGINE_ROOT) not in sys.path:
    sys.path.insert(0, str(ENGINE_ROOT))

from integrations.mistral.coding_agent import (
    TrajectoryLogger,
    apply_code_diff,
    configure_tools,
    create_mistral_llm,
    get_file_outline,
    list_project_files,
    load_project_context,
    read_file_lines,
    run_coding_task,
    run_linter_and_tests,
    search_codebase,
    trim_agent_context,
)


def _ruff_exe() -> str:
    return "ruff"


def test_search_read_outline_and_diff_tools(tmp_path: Path) -> None:
    sample_py = tmp_path / "auth.py"
    sample_py.write_text(
        "class AuthService:\n"
        "    def verify_token(self, token: str) -> bool:\n"
        "        return token == 'bad'\n",
        encoding="utf-8",
    )

    sample_kt = tmp_path / "Bridge.kt"
    sample_kt.write_text(
        "package com.alone\n"
        "class MistralBridge {\n"
        "    suspend fun send(query: String): String = query\n"
        "}\n",
        encoding="utf-8",
    )

    configure_tools(workspace_root=tmp_path, interactive_approval=False)

    # 1. List & Search
    files_out = list_project_files.invoke({"directory": ".", "max_depth": 2})
    assert "auth.py" in files_out
    assert "Bridge.kt" in files_out

    search_out = search_codebase.invoke({"query": "verify_token", "directory": "."})
    assert "auth.py:2:" in search_out

    # 2. AST Outline (Python + Kotlin)
    py_outline = get_file_outline.invoke({"file_path": "auth.py"})
    assert "class AuthService" in py_outline
    assert "def verify_token(self, token)" in py_outline

    kt_outline = get_file_outline.invoke({"file_path": "Bridge.kt"})
    assert "class MistralBridge" in kt_outline
    assert "suspend fun send" in kt_outline

    # 3. Line-numbered read
    read_out = read_file_lines.invoke({"file_path": "auth.py", "start_line": 1, "end_line": 10})
    assert "3:         return token == 'bad'" in read_out

    # 4. Path traversal protection
    traversal_out = read_file_lines.invoke({"file_path": "../../etc/passwd"})
    assert "Access denied" in traversal_out

    # 5. Surgical diff patching & error guards
    missing_out = apply_code_diff.invoke({
        "file_path": "auth.py",
        "target_block": "nonexistent_block",
        "replacement_block": "x",
    })
    assert "not found verbatim" in missing_out

    ok_out = apply_code_diff.invoke({
        "file_path": "auth.py",
        "target_block": "        return token == 'bad'",
        "replacement_block": "        return bool(token and token.startswith('valid_'))",
    })
    assert "Successfully patched" in ok_out
    assert "startswith('valid_')" in sample_py.read_text(encoding="utf-8")


def test_verification_gate_safety_and_ruff(tmp_path: Path) -> None:
    buggy = tmp_path / "buggy.py"
    buggy.write_text("import os\n\ndef add(a: int, b: int) -> int:\n    return a + b\n", encoding="utf-8")

    configure_tools(workspace_root=tmp_path, interactive_approval=False)

    # Unsafe command must be blocked in headless mode
    blocked = run_linter_and_tests.invoke({"command": "rm -rf /tmp/nonexistent"})
    assert "Blocked in headless mode" in blocked

    # Ruff must catch unused import `os` (exit code 1)
    fail_out = run_linter_and_tests.invoke({"command": f"{_ruff_exe()} check buggy.py"})
    assert "Exit Code: 1" in fail_out
    assert "F401" in fail_out

    # Fix with apply_code_diff and re-verify -> exit code 0
    apply_code_diff.invoke({
        "file_path": "buggy.py",
        "target_block": "import os\n\n",
        "replacement_block": "",
    })
    pass_out = run_linter_and_tests.invoke({"command": f"{_ruff_exe()} check buggy.py"})
    assert "Exit Code: 0" in pass_out


def test_context_trimming_and_mistral_md_loader() -> None:
    repo_root = ENGINE_ROOT.parents[1]
    ctx = load_project_context(repo_root)
    assert "MISTRAL.md" in ctx
    assert "BACKEND/alone_engine" in ctx

    # Build 18 messages with verbose old ToolMessages
    msgs: list[BaseMessage] = [AIMessage(content="Initial task")]
    for i in range(16):
        msgs.append(ToolMessage(content=f"Line 1 log {i}\n" + ("X" * 600), tool_call_id=f"tc_{i}", name="search_codebase"))
    msgs.append(AIMessage(content="Latest turn"))

    trimmed = trim_agent_context(msgs, max_recent_messages=6, max_old_tool_chars=200)
    assert len(trimmed) == len(msgs)
    assert "[Trimmed old tool output" in str(trimmed[2].content)
    # Recent messages remain intact
    assert "X" * 500 in str(trimmed[-2].content)


def test_mistral_llm_binding_compatibility() -> None:
    """Confirms real ChatMistralAI instantiates cleanly and binds all coding tools with temp=0."""
    llm = create_mistral_llm(model="devstral-small-latest", api_key="test-key-only", temperature=0.0)
    bound = llm.bind_tools([search_codebase, get_file_outline, read_file_lines, apply_code_diff, run_linter_and_tests])
    assert bound is not None


class _SelfCorrectingMockLLM:
    """
    Deterministic tool-calling LLM simulating a full Mistral self-correction cycle:
      Turn 1: get_file_outline + read_file_lines
      Turn 2: apply_code_diff introducing an unused import bug -> run_linter_and_tests (FAILS exit code 1)
      Turn 3: Inspects ruff error -> apply_code_diff fixing the bug -> run_linter_and_tests (PASSES exit code 0)
      Turn 4: Final verified summary response
    """

    def __init__(self, ruff_cmd: str):
        self.ruff_cmd = ruff_cmd
        self.turn = 0

    def bind_tools(self, tools: Any) -> _SelfCorrectingMockLLM:
        return self

    async def ainvoke(self, messages: list[BaseMessage]) -> AIMessage:
        self.turn += 1
        if self.turn == 1:
            return AIMessage(
                content="",
                tool_calls=[
                    {"id": "c1", "name": "get_file_outline", "args": {"file_path": "calc.py"}},
                    {"id": "c2", "name": "read_file_lines", "args": {"file_path": "calc.py", "start_line": 1, "end_line": 50}},
                ],
            )
        if self.turn == 2:
            # Introduce a fix with an accidental unused import to prove the verification gate catches it
            return AIMessage(
                content="",
                tool_calls=[
                    {
                        "id": "c3",
                        "name": "apply_code_diff",
                        "args": {
                            "file_path": "calc.py",
                            "target_block": "def multiply(a: int, b: int) -> int:\n    return a + b",
                            "replacement_block": "import sys\n\ndef multiply(a: int, b: int) -> int:\n    return a * b",
                        },
                    },
                    {
                        "id": "c4",
                        "name": "run_linter_and_tests",
                        "args": {"command": f"{self.ruff_cmd} check calc.py"},
                    },
                ],
            )
        if self.turn == 3:
            # Verify the agent actually received the ruff F401 error in ToolMessage
            last_tool_output = str(messages[-1].content)
            assert "Exit Code: 1" in last_tool_output
            assert "F401" in last_tool_output
            # Self-correct by removing the unused import and re-running ruff
            return AIMessage(
                content="",
                tool_calls=[
                    {
                        "id": "c5",
                        "name": "apply_code_diff",
                        "args": {
                            "file_path": "calc.py",
                            "target_block": "import sys\n\ndef multiply",
                            "replacement_block": "def multiply",
                        },
                    },
                    {
                        "id": "c6",
                        "name": "run_linter_and_tests",
                        "args": {"command": f"{self.ruff_cmd} check calc.py"},
                    },
                ],
            )
        # Turn 4: Confirm Exit Code 0 and finish
        assert "Exit Code: 0" in str(messages[-1].content)
        return AIMessage(content="Fixed multiply() bug in calc.py and verified ruff check passes with exit code 0.")


@pytest.mark.asyncio
async def test_full_langgraph_cyclic_self_correction_loop(tmp_path: Path) -> None:
    target_file = tmp_path / "calc.py"
    target_file.write_text("def multiply(a: int, b: int) -> int:\n    return a + b\n", encoding="utf-8")

    mock_llm = _SelfCorrectingMockLLM(ruff_cmd=_ruff_exe())
    result = await run_coding_task(
        task="Fix the bug in calc.py where multiply adds instead of multiplies, and verify with ruff.",
        workspace_root=tmp_path,
        model="devstral-small-latest",
        enable_mcp=False,
        interactive_approval=False,
        auto_approve_safe=True,
        log_trajectory=False,
        llm_override=mock_llm,
    )

    assert result["success"] is True
    assert result["verification_passed"] is True
    assert "return a * b" in target_file.read_text(encoding="utf-8")
    assert "import sys" not in target_file.read_text(encoding="utf-8")
    assert "exit code 0" in result["final_response"].lower()

    # Verify TrajectoryLogger JSONL recording
    traj_path = tmp_path / "traj.jsonl"
    TrajectoryLogger(log_path=traj_path).record(
        task="Fix multiply",
        model="devstral-small-latest",
        messages=[AIMessage(content="done")],
        verified=True,
    )
    saved = json.loads(traj_path.read_text(encoding="utf-8").strip())
    assert saved["verified"] is True
    assert saved["model"] == "devstral-small-latest"
