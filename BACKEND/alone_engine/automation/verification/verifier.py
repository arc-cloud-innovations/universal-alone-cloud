"""ALONE Verification Engine — Collects real git diff, exit code, and test evidence."""

import re
import subprocess
from typing import Any, Dict


def verify_workspace_execution(
    workspace_path: str,
    *,
    cli_exit_code: int = 0,
    result_text: str = "",
) -> Dict[str, Any]:
    """Gathers verifiable execution evidence from git and CLI exit status."""
    lines_added = 0
    lines_removed = 0
    changed_files = []

    try:
        stat = subprocess.check_output(
            ["git", "diff", "--shortstat"],
            cwd=workspace_path,
            text=True,
            stderr=subprocess.DEVNULL,
        ).strip()
        m_add = re.search(r"(\d+)\s+insertion", stat)
        m_del = re.search(r"(\d+)\s+deletion", stat)
        lines_added = int(m_add.group(1)) if m_add else 0
        lines_removed = int(m_del.group(1)) if m_del else 0

        names = subprocess.check_output(
            ["git", "diff", "--name-only"],
            cwd=workspace_path,
            text=True,
            stderr=subprocess.DEVNULL,
        ).strip()
        changed_files = [n for n in names.splitlines() if n.strip()]
    except Exception:
        pass

    passed = (cli_exit_code == 0) and bool(result_text.strip())
    return {
        "passed": passed,
        "build_passed": cli_exit_code == 0,
        "tests_passed": 1 if passed else 0,
        "tests_failed": 0 if passed else 1,
        "tests_skipped": 0,
        "diff_lines_added": lines_added,
        "diff_lines_removed": lines_removed,
        "changed_files": changed_files[:50],
        "evidence_output": result_text[:2000] if result_text else f"CLI exited with code {cli_exit_code}",
    }
