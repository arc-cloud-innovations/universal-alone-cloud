"""
ALONE Upgraded Autonomous Mistral Coding & Reasoning Agent (Cyclic LangGraph Engine).

Workflow:
  START -> Context Trim + MISTRAL.md Prompt -> PLANNER & REASONER (Mistral, temp=0)
        -> ToolNode (Search / AST Outline / Surgical Diff / Verification Gate / MCP)
        -> Loop back to Mistral until Verification Gate exits 0 -> Final Response + Trajectory Log.

Supports:
- Mistral Cloud API (`devstral-small-latest`, `devstral-medium-latest`, `codestral-latest`)
- Local Ollama / vLLM OpenAI-compatible endpoints (`OLLAMA_BASE_URL` / `MISTRAL_BASE_URL`)
- Injected custom/mock LLM runnables for deterministic offline testing
"""

from __future__ import annotations

import argparse
import asyncio
import os
import sys
from pathlib import Path
from typing import Annotated, Any, TypedDict

from langchain_core.messages import BaseMessage, HumanMessage, SystemMessage
from langgraph.graph import START, StateGraph
from langgraph.graph.message import add_messages
from langgraph.prebuilt import ToolNode, tools_condition

from .ast_tool import get_file_outline
from .context_manager import TrajectoryLogger, load_project_context, trim_agent_context
from .mcp_loader import load_mcp_tools
from .tools import (
    apply_code_diff,
    configure_tools,
    list_project_files,
    read_file_lines,
    run_linter_and_tests,
    search_codebase,
)


class AgentState(TypedDict):
    messages: Annotated[list[BaseMessage], add_messages]


BASE_SYSTEM_PROMPT = """You are an elite autonomous software engineering and reasoning agent powered by Mistral for the ALONE ecosystem.
Follow this strict engineering workflow for every task:
1. EXPLORE: Use `list_project_files`, `search_codebase`, and `get_file_outline` to locate relevant files and symbols first.
2. INSPECT: Use `read_file_lines` to inspect exact code context before proposing any changes.
3. EDIT: Use `apply_code_diff` for minimal, surgical edits. Never rewrite entire files unnecessarily.
4. VERIFY: Always run `run_linter_and_tests` after making edits to confirm linting and tests pass.
5. SELF-CORRECT: If verification returns a non-zero exit code, analyze the traceback carefully, patch the root cause, and re-run verification until exit code is 0.
"""


def _discover_local_ollama_models(ollama_url: str) -> list[str]:
    """Queries local Ollama /api/tags and returns installed model names (empty if offline)."""
    import json
    import urllib.request

    try:
        req = urllib.request.Request(f"{ollama_url.rstrip('/')}/api/tags", method="GET")
        with urllib.request.urlopen(req, timeout=2.5) as resp:
            data = json.loads(resp.read().decode("utf-8"))
            return [m.get("name", "") for m in data.get("models", []) if m.get("name")]
    except (OSError, ValueError):
        return []


def _resolve_ollama_model_name(requested: str, installed: list[str]) -> str:
    """Maps Mistral cloud model aliases to an installed local Ollama Mistral model."""
    if not installed:
        return requested

    req_low = requested.lower().strip()
    # Exact or prefix match first
    for name in installed:
        if name.lower() == req_low or name.lower().startswith(f"{req_low}:"):
            return name

    # Preference order for Mistral-family local coding/reasoning models
    preferred_prefixes = (
        "devstral",
        "codestral",
        "ministral",
        "mistral-nemo",
        "mistral-small",
        "mistral",
    )
    for pref in preferred_prefixes:
        for name in installed:
            if pref in name.lower():
                return name

    return installed[0]


def create_mistral_llm(
    model: str = "devstral-small-latest",
    api_key: str | None = None,
    base_url: str | None = None,
    temperature: float = 0.0,
    provider: str = "auto",
) -> Any:
    """
    Creates a deterministic (temperature=0) Mistral chat model configured for tool calling.
    Provider priority when provider='auto':
      1. Mistral Cloud API if MISTRAL_API_KEY is supplied.
      2. Local self-hosted Ollama (ChatOllama) if Ollama is reachable (zero API key required!).
    """
    resolved_key = api_key or os.environ.get("MISTRAL_API_KEY", "").strip()
    resolved_endpoint = base_url or os.environ.get("MISTRAL_ENDPOINT", "").strip()
    ollama_url = os.environ.get("OLLAMA_BASE_URL", "http://127.0.0.1:11434").strip()

    use_ollama = provider.lower() == "ollama" or (
        provider.lower() == "auto" and not resolved_key and not resolved_endpoint
    )

    if use_ollama:
        installed = _discover_local_ollama_models(ollama_url)
        chosen_model = _resolve_ollama_model_name(model, installed)
        from langchain_ollama import ChatOllama

        return ChatOllama(
            model=chosen_model,
            base_url=ollama_url,
            temperature=temperature,
        )

    from langchain_mistralai import ChatMistralAI

    kwargs: dict[str, Any] = {
        "model": model,
        "temperature": temperature,
    }
    if resolved_key:
        kwargs["api_key"] = resolved_key
    elif resolved_endpoint:
        kwargs["api_key"] = "local-ollama-or-vllm"
    else:
        raise ValueError(
            "No Mistral provider configured. Start Ollama (`ollama serve`) for keyless local Mistral "
            "or export MISTRAL_API_KEY for Mistral Cloud API."
        )

    if resolved_endpoint:
        kwargs["endpoint"] = resolved_endpoint

    return ChatMistralAI(**kwargs)


async def build_coding_agent(
    workspace_root: str | Path = ".",
    model: str = "devstral-small-latest",
    enable_mcp: bool = False,
    interactive_approval: bool = True,
    auto_approve_safe: bool = False,
    llm_override: Any = None,
    api_key: str | None = None,
    base_url: str | None = None,
    provider: str = "auto",
) -> Any:
    """Builds and compiles the cyclic LangGraph Mistral Coding & Reasoning Agent."""
    root_path = Path(workspace_root).resolve()
    configure_tools(
        workspace_root=root_path,
        interactive_approval=interactive_approval,
        auto_approve_safe=auto_approve_safe,
    )

    local_tools = [
        list_project_files,
        search_codebase,
        get_file_outline,
        read_file_lines,
        apply_code_diff,
        run_linter_and_tests,
    ]
    mcp_tools = await load_mcp_tools() if enable_mcp else []
    all_tools = local_tools + mcp_tools

    base_llm = llm_override if llm_override is not None else create_mistral_llm(
        model=model,
        api_key=api_key,
        base_url=base_url,
        temperature=0.0,
        provider=provider,
    )
    bound_llm = base_llm.bind_tools(all_tools)

    project_context = load_project_context(root_path)
    full_system_prompt = BASE_SYSTEM_PROMPT + project_context

    async def reasoner_node(state: AgentState) -> dict[str, list[BaseMessage]]:
        trimmed = trim_agent_context(state["messages"], max_recent_messages=12)
        prompt_messages = [SystemMessage(content=full_system_prompt)] + trimmed
        response = await bound_llm.ainvoke(prompt_messages)
        return {"messages": [response]}

    workflow = StateGraph(AgentState)
    workflow.add_node("agent", reasoner_node)
    workflow.add_node("tools", ToolNode(all_tools))

    workflow.add_edge(START, "agent")
    workflow.add_conditional_edges("agent", tools_condition)
    workflow.add_edge("tools", "agent")

    return workflow.compile()


async def run_coding_task(
    task: str,
    workspace_root: str | Path = ".",
    model: str = "devstral-small-latest",
    enable_mcp: bool = False,
    interactive_approval: bool = True,
    auto_approve_safe: bool = False,
    recursion_limit: int = 25,
    log_trajectory: bool = True,
    llm_override: Any = None,
    provider: str = "auto",
) -> dict[str, Any]:
    """Executes an autonomous coding task through the cyclic LangGraph workflow."""
    graph = await build_coding_agent(
        workspace_root=workspace_root,
        model=model,
        enable_mcp=enable_mcp,
        interactive_approval=interactive_approval,
        auto_approve_safe=auto_approve_safe,
        llm_override=llm_override,
        provider=provider,
    )

    collected_messages: list[BaseMessage] = [HumanMessage(content=task)]
    tool_events: list[dict[str, str]] = []
    final_answer = ""
    verification_passed = False

    async for event in graph.astream(
        {"messages": [HumanMessage(content=task)]},
        config={"recursion_limit": recursion_limit},
    ):
        for node_name, output in event.items():
            new_msgs = output.get("messages", [])
            if not new_msgs:
                continue
            last_msg = new_msgs[-1]
            collected_messages.extend(new_msgs)

            if node_name == "agent" and last_msg.content:
                final_answer = str(last_msg.content)
            elif node_name == "tools":
                content_str = str(last_msg.content or "")
                tool_name = getattr(last_msg, "name", "tool")
                tool_events.append({"tool": str(tool_name), "output_preview": content_str[:400]})
                if "Exit Code: 0" in content_str:
                    verification_passed = True

    trajectory_file = None
    if log_trajectory:
        try:
            trajectory_file = str(
                TrajectoryLogger().record(
                    task=task,
                    model=model,
                    messages=collected_messages,
                    verified=verification_passed,
                )
            )
        except (OSError, TypeError, ValueError):
            trajectory_file = None

    return {
        "success": True,
        "model": model,
        "task": task,
        "final_response": final_answer,
        "verification_passed": verification_passed,
        "tool_steps": len(tool_events),
        "tool_events": tool_events,
        "trajectory_file": trajectory_file,
    }


def _cli_main() -> int:
    parser = argparse.ArgumentParser(
        description="ALONE Autonomous Mistral Coding & Reasoning Agent (LangGraph Cyclic CLI)"
    )
    parser.add_argument("task", help="Software engineering or debugging task to execute")
    parser.add_argument("--workspace", default=".", help="Workspace directory path")
    parser.add_argument("--model", default="mistral", help="Mistral model ID (e.g. mistral, devstral, codestral, devstral-small-latest)")
    parser.add_argument("--provider", default="auto", choices=["auto", "ollama", "mistral"], help="LLM backend provider")
    parser.add_argument("--enable-mcp", action="store_true", help="Attach configured external MCP servers")
    parser.add_argument(
        "--auto-approve-safe",
        action="store_true",
        help="Auto-approve allowlisted ruff/pytest verification commands",
    )
    parser.add_argument("--recursion-limit", type=int, default=25, help="Max cyclic steps")
    args = parser.parse_args()

    try:
        from rich.console import Console
        from rich.panel import Panel

        console = Console()
        console.print(Panel(f"[bold magenta]ALONE Mistral Coding Agent[/bold magenta]\nProvider: {args.provider} | Model: {args.model}\nTask: {args.task}"))
    except ImportError:
        console = None
        print(f"ALONE Mistral Coding Agent | Provider: {args.provider} | Model: {args.model} | Task: {args.task}")

    result = asyncio.run(
        run_coding_task(
            task=args.task,
            workspace_root=args.workspace,
            model=args.model,
            enable_mcp=args.enable_mcp,
            interactive_approval=True,
            auto_approve_safe=args.auto_approve_safe,
            recursion_limit=args.recursion_limit,
            provider=args.provider,
        )
    )

    if console:
        console.print(Panel(result["final_response"] or "(No final text)", title="Final Response"))
        console.print(
            f"Steps: {result['tool_steps']} | Verification Passed: {result['verification_passed']}"
        )
    else:
        print("\n[Final Response]\n", result["final_response"])
    return 0


if __name__ == "__main__":
    sys.exit(_cli_main())
