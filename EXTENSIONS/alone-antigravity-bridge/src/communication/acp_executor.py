"""Official Antigravity CLI / ACP Execution Adapter (`agy acp --stdio` & `agy -p`)."""

import shutil
import subprocess
from typing import Optional


class AntigravityExecutor:
    """Interfaces with the officially supported `agy` CLI binary (ACP / print mode)."""

    def __init__(self, executable: Optional[str] = None) -> None:
        self.executable = executable or shutil.which("agy") or "/Users/revengecompany/.local/bin/agy"

    def is_available(self) -> bool:
        return bool(shutil.which(self.executable) or shutil.which("agy"))

    def get_cli_version(self) -> str:
        try:
            proc = subprocess.run([self.executable, "--version"], capture_output=True, text=True, timeout=5)
            return proc.stdout.strip() or "unknown"
        except Exception:
            return "unknown"

    def run_headless_prompt(self, prompt: str, workspace_dir: str, timeout_s: int = 120) -> str:
        """Executes a single non-interactive prompt via `agy -p` inside the authorized workspace."""
        proc = subprocess.run(
            [self.executable, "-p", prompt],
            cwd=workspace_dir,
            capture_output=True,
            text=True,
            timeout=timeout_s,
        )
        if proc.returncode != 0 and not proc.stdout.strip():
            raise RuntimeError(proc.stderr.strip() or f"agy exited with code {proc.returncode}")
        return proc.stdout.strip()
