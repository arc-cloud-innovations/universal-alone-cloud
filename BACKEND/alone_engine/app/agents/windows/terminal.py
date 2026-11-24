import subprocess
from typing import Dict, Any


class WindowsTerminalController:
    """Safely executes PowerShell/cmd commands on Windows."""

    @staticmethod
    def run_command(command: str, cwd: str = ".", timeout_seconds: int = 15) -> Dict[str, Any]:
        try:
            res = subprocess.run(
                ["powershell", "-Command", command],
                cwd=cwd,
                capture_output=True,
                text=True,
                timeout=timeout_seconds
            )
            return {
                "success": res.returncode == 0,
                "exit_code": res.returncode,
                "stdout": res.stdout,
                "stderr": res.stderr
            }
        except Exception as e:
            return {
                "success": False,
                "exit_code": -1,
                "stdout": "",
                "stderr": str(e)
            }
