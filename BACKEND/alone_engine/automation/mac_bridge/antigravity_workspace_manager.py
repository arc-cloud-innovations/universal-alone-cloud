"""
ALONE — Antigravity Workspace Manager.
Manages authorized project directories, enforces workspace sandboxing,
tracks git status, provides branch isolation, and tracks file modifications.
"""

import os
import subprocess
from typing import Dict, List, Optional


class AntigravityWorkspaceManager:
    """Controls authorized project directories and working copy state."""

    DEFAULT_WORKSPACE = os.getenv("ALONE_WORKSPACE_DIR") or os.getcwd()

    def __init__(self, authorized_roots: Optional[List[str]] = None):
        self._authorized_roots = [
            os.path.abspath(r) for r in (authorized_roots or [self.DEFAULT_WORKSPACE])
        ]
        self._active_workspace = self._authorized_roots[0] if self._authorized_roots else self.DEFAULT_WORKSPACE

    @property
    def active_workspace(self) -> str:
        return self._active_workspace

    def register_workspace(self, path: str) -> bool:
        abs_p = os.path.abspath(path)
        if os.path.isdir(abs_p):
            if abs_p not in self._authorized_roots:
                self._authorized_roots.append(abs_p)
            return True
        return False

    def set_active_workspace(self, path: str) -> bool:
        abs_p = os.path.abspath(path)
        if self.is_authorized(abs_p) and os.path.isdir(abs_p):
            self._active_workspace = abs_p
            return True
        return False

    def is_authorized(self, path: str) -> bool:
        abs_p = os.path.abspath(path)
        return any(
            abs_p == root or abs_p.startswith(root + os.sep)
            for root in self._authorized_roots
        )

    def get_git_status(self, workspace: Optional[str] = None) -> Dict[str, str]:
        target = workspace or self._active_workspace
        try:
            branch_out = subprocess.check_output(
                ["git", "rev-parse", "--abbrev-ref", "HEAD"],
                cwd=target,
                text=True,
                stderr=subprocess.DEVNULL,
            ).strip()
        except Exception:
            branch_out = "unknown"

        try:
            stat_out = subprocess.check_output(
                ["git", "diff", "--shortstat"],
                cwd=target,
                text=True,
                stderr=subprocess.DEVNULL,
            ).strip()
        except Exception:
            stat_out = ""

        return {"branch": branch_out, "stat": stat_out}

    def list_authorized_projects(self) -> List[Dict[str, str]]:
        projects = []
        for root in self._authorized_roots:
            projects.append(
                {
                    "project_id": os.path.basename(root) or "root",
                    "path": root,
                    "exists": str(os.path.isdir(root)),
                }
            )
        return projects
