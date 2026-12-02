import subprocess
import os
from typing import Dict, Any
from app.utils.logger import get_logger

logger = get_logger("agent.macos.terminal")


class MacOSTerminalController:
    """Safely executes authorized terminal commands on macOS."""

    @staticmethod
    def run_command(command: str, cwd: str = ".", timeout_seconds: int = 15) -> Dict[str, Any]:
        logger.info(f"Executing terminal command: {command}")
        try:
            expanded_cwd = os.path.abspath(os.path.expanduser(cwd))
            res = subprocess.run(
                command,
                shell=True,
                cwd=expanded_cwd,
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
        except subprocess.TimeoutExpired:
            return {
                "success": False,
                "exit_code": -1,
                "stdout": "",
                "stderr": f"Command timed out after {timeout_seconds} seconds."
            }
        except Exception as e:
            return {
                "success": False,
                "exit_code": -1,
                "stdout": "",
                "stderr": str(e)
            }
