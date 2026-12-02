"""
Core surgical coding tools for the ALONE Mistral Coding & Reasoning Agent.
Provides fast search (ripgrep -> git grep -> Python regex fallback), line-numbered reads,
verbatim unique-match diff patching, directory exploration, and a dual-mode verification gate.
"""

from __future__ import annotations

import os
import re
import shlex
import shutil
import subprocess
import sys
from collections.abc import Callable
from pathlib import Path

from langchain_core.tools import tool

# Runtime configuration for workspace root and approval policy
_WORKSPACE_ROOT: Path = Path.cwd().resolve()
_INTERACTIVE_APPROVAL: bool = True
_AUTO_APPROVE_SAFE: bool = False
_APPROVAL_CALLBACK: Callable[[str], bool] | None = None

SKIP_DIRS = {
    ".git",
    ".venv",
    ".venv-coding-agent",
    "node_modules",
    "__pycache__",
    "build",
    ".gradle",
    "dist",
    ".idea",
    "Models",
}

SAFE_COMMAND_PREFIXES = (
    "ruff ",
    "pytest",
    "python -m py_compile",
    "python3 -m py_compile",
    "git status",
    "git diff",
    "mypy ",
    "flake8 ",
)


def configure_tools(
    workspace_root: str | Path | None = None,
    interactive_approval: bool = True,
    auto_approve_safe: bool = False,
    approval_callback: Callable[[str], bool] | None = None,
) -> None:
    """Configures workspace confinement and terminal approval policy for agent tools."""
    global _WORKSPACE_ROOT, _INTERACTIVE_APPROVAL, _AUTO_APPROVE_SAFE, _APPROVAL_CALLBACK
    if workspace_root is not None:
        _WORKSPACE_ROOT = Path(workspace_root).resolve()
    _INTERACTIVE_APPROVAL = interactive_approval
    _AUTO_APPROVE_SAFE = auto_approve_safe
    _APPROVAL_CALLBACK = approval_callback


def _resolve_safe_path(raw_path: str) -> Path:
    """Resolves a path inside the configured workspace root and prevents path traversal."""
    p = Path(raw_path)
    resolved = p.resolve() if p.is_absolute() else (_WORKSPACE_ROOT / p).resolve()
    try:
        resolved.relative_to(_WORKSPACE_ROOT)
    except ValueError as exc:
        raise ValueError(
            f"Access denied: '{raw_path}' escapes workspace root '{_WORKSPACE_ROOT}'."
        ) from exc
    return resolved


def _is_safe_verification_command(command: str) -> bool:
    """Checks whether every chained segment of a shell command is in the safe verification allowlist."""
    segments = [seg.strip() for seg in re.split(r"&&|\|\||;", command) if seg.strip()]
    if not segments:
        return False
    for seg in segments:
        try:
            tokens = shlex.split(seg)
        except ValueError:
            return False
        if not tokens:
            return False
        exe_name = os.path.basename(tokens[0])
        normalized = " ".join([exe_name, *tokens[1:]]).strip()
        if not any(
            normalized.startswith(prefix) or normalized == prefix.strip()
            for prefix in SAFE_COMMAND_PREFIXES
        ):
            return False
    return True


def _python_regex_search(query: str, target_dir: Path, max_matches: int = 30) -> str:
    """Fast pure-Python regex search fallback when ripgrep is unavailable."""
    try:
        pattern = re.compile(query)
    except re.error:
        pattern = re.compile(re.escape(query))

    matches: list[str] = []
    for root, dirs, files in os.walk(target_dir):
        dirs[:] = [d for d in dirs if d not in SKIP_DIRS]
        for fname in files:
            fpath = Path(root) / fname
            if fpath.suffix.lower() in {".png", ".jpg", ".jpeg", ".pdf", ".apk", ".dex", ".pyc", ".safetensors", ".gguf", ".jar", ".zip"}:
                continue
            try:
                with open(fpath, "r", encoding="utf-8", errors="ignore") as f:
                    for lineno, line in enumerate(f, start=1):
                        if pattern.search(line):
                            rel = fpath.relative_to(_WORKSPACE_ROOT)
                            matches.append(f"{rel}:{lineno}:{line.rstrip()}")
                            if len(matches) >= max_matches:
                                return "\n".join(matches)
            except OSError:
                continue
    return "\n".join(matches) if matches else "No matches found."


@tool
def search_codebase(query: str, directory: str = ".") -> str:
    """Searches for exact text or regex patterns across the codebase using ripgrep (with git grep / Python fallback)."""
    try:
        target_dir = _resolve_safe_path(directory)
        if not target_dir.exists():
            return f"Error: Directory '{directory}' does not exist."

        if shutil.which("rg"):
            result = subprocess.run(
                ["rg", "-n", "--max-count", "30", query, str(target_dir)],
                capture_output=True,
                text=True,
                check=False,
                timeout=20,
            )
            if result.stdout.strip():
                return result.stdout[:4000]
            if result.returncode == 1:
                return "No matches found."

        if shutil.which("git") and (_WORKSPACE_ROOT / ".git").exists():
            result = subprocess.run(
                ["git", "grep", "-n", "-E", "--max-count", "30", query, "--", str(target_dir)],
                cwd=str(_WORKSPACE_ROOT),
                capture_output=True,
                text=True,
                check=False,
                timeout=20,
            )
            if result.stdout.strip():
                return result.stdout[:4000]
            if result.returncode == 1:
                return "No matches found."

        return _python_regex_search(query, target_dir, max_matches=30)[:4000]
    except (OSError, ValueError, subprocess.SubprocessError) as e:
        return f"Search error: {e}"


@tool
def list_project_files(directory: str = ".", max_depth: int = 3) -> str:
    """Lists source files in a directory up to max_depth, ignoring build and cache folders."""
    try:
        target_dir = _resolve_safe_path(directory)
        if not target_dir.is_dir():
            return f"Error: '{directory}' is not a directory."

        base_depth = len(target_dir.parts)
        entries: list[str] = []
        for root, dirs, files in os.walk(target_dir):
            cur_path = Path(root)
            depth = len(cur_path.parts) - base_depth
            dirs[:] = sorted(d for d in dirs if d not in SKIP_DIRS)
            if depth >= max_depth:
                dirs[:] = []
            for fname in sorted(files):
                rel = (cur_path / fname).relative_to(_WORKSPACE_ROOT)
                entries.append(str(rel))
                if len(entries) >= 150:
                    entries.append("... (truncated at 150 files)")
                    return "\n".join(entries)
        return "\n".join(entries) if entries else "Directory is empty."
    except (OSError, ValueError) as e:
        return f"List error: {e}"


@tool
def read_file_lines(file_path: str, start_line: int = 1, end_line: int = 200) -> str:
    """Reads specific line ranges from a file with 1-based line numbers attached."""
    try:
        resolved = _resolve_safe_path(file_path)
        if not resolved.is_file():
            return f"Error: File '{file_path}' does not exist."

        with open(resolved, "r", encoding="utf-8", errors="replace") as f:
            lines = f.readlines()

        total = len(lines)
        start_idx = max(0, start_line - 1)
        end_idx = min(total, max(start_line, end_line))
        selected = lines[start_idx:end_idx]
        numbered = [f"{i + start_idx + 1}: {line}" for i, line in enumerate(selected)]
        header = f"# {file_path} (lines {start_idx + 1}-{end_idx} of {total})\n"
        return header + "".join(numbered)
    except (OSError, ValueError) as e:
        return f"Read error: {e}"


@tool
def apply_code_diff(file_path: str, target_block: str, replacement_block: str) -> str:
    """Replaces an exact block of existing code with a new block.
    Always read the file first to ensure target_block matches character-for-character.
    """
    try:
        resolved = _resolve_safe_path(file_path)
        if not resolved.is_file():
            return f"Error: File '{file_path}' not found."

        with open(resolved, "r", encoding="utf-8") as f:
            content = f.read()

        if target_block not in content:
            return (
                "Error: target_block not found verbatim in file. Read the file again "
                "to verify exact indentation and whitespace."
            )

        occurrences = content.count(target_block)
        if occurrences > 1:
            return (
                f"Error: target_block appears {occurrences} times. Include more surrounding "
                "lines to make the match unique."
            )

        new_content = content.replace(target_block, replacement_block, 1)
        with open(resolved, "w", encoding="utf-8") as f:
            f.write(new_content)
        return f"Successfully patched {file_path}."
    except (OSError, ValueError) as e:
        return f"Diff error: {e}"


@tool
def run_linter_and_tests(command: str = "ruff check . && pytest") -> str:
    """Executes a linter or test suite command and returns exit code + stdout/stderr.
    Use this after every code edit to verify changes.
    """
    cmd = command.strip()
    if not cmd:
        return "Error: Empty command."

    # Safety Gate: approve automatically only when safe & allowed; otherwise request confirmation
    is_safe = _is_safe_verification_command(cmd)
    if _APPROVAL_CALLBACK is not None:
        if not _APPROVAL_CALLBACK(cmd):
            return "Command execution rejected by approval policy."
    elif _INTERACTIVE_APPROVAL:
        if not (_AUTO_APPROVE_SAFE and is_safe):
            approval = input(f"\n[APPROVAL REQUIRED] Run terminal command: `{cmd}`? (y/n): ")
            if approval.strip().lower() != "y":
                return "Command execution rejected by user."
    else:
        # Headless / API mode: strictly allow safe verification commands only
        if not is_safe:
            return (
                f"Blocked in headless mode: '{cmd}' is not in the allowlisted verification commands "
                f"({', '.join(p.strip() for p in SAFE_COMMAND_PREFIXES)})."
            )

    try:
        exec_env = os.environ.copy()
        venv_bin = str(Path(sys.executable).parent)
        exec_env["PATH"] = f"{venv_bin}{os.pathsep}{exec_env.get('PATH', '')}"

        result = subprocess.run(
            cmd,
            shell=True,
            check=False,
            cwd=str(_WORKSPACE_ROOT),
            env=exec_env,
            capture_output=True,
            text=True,
            timeout=60,
        )
        output = (
            f"Exit Code: {result.returncode}\n"
            f"STDOUT:\n{result.stdout}\n"
            f"STDERR:\n{result.stderr}"
        )
        return output[:4000]
    except subprocess.TimeoutExpired:
        return "Execution error: Command timed out after 60s."
    except (OSError, ValueError, subprocess.SubprocessError) as e:
        return f"Execution error: {e}"
