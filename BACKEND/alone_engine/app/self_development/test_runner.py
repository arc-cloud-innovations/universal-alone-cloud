import os
import sys
import subprocess
from typing import Dict, Any, List, Optional
from app.utils.logger import get_logger

logger = get_logger("self_development.test_runner")


class TestRunner:
    """Executes test suites and collects test metrics."""

    def __init__(self, project_root: str):
        self.project_root = project_root

    def run_tests(self, test_targets: Optional[List[str]] = None) -> Dict[str, Any]:
        """Executes pytest against target test suites."""
        venv_python = os.path.join(self.project_root, ".venv", "bin", "python")
        python_bin = venv_python if os.path.exists(venv_python) else sys.executable

        cmd = [python_bin, "-m", "pytest"]
        if test_targets:
            cmd.extend([os.path.join(self.project_root, t) for t in test_targets if os.path.exists(os.path.join(self.project_root, t))])
        else:
            cmd.append(os.path.join(self.project_root, "tests"))

        cmd.extend(["-v", "--disable-warnings"])

        logger.info(f"Running automated verification: {' '.join(cmd)}")
        try:
            res = subprocess.run(
                cmd,
                cwd=self.project_root,
                capture_output=True,
                text=True,
                timeout=30
            )
            passed = res.returncode == 0
            return {
                "success": passed,
                "exit_code": res.returncode,
                "stdout": res.stdout,
                "stderr": res.stderr
            }
        except subprocess.TimeoutExpired:
            return {
                "success": False,
                "exit_code": -1,
                "stdout": "",
                "stderr": "Test suite timed out after 30 seconds."
            }
        except Exception as e:
            return {
                "success": False,
                "exit_code": -1,
                "stdout": "",
                "stderr": str(e)
            }
