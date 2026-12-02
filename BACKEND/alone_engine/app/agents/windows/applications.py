import subprocess
import os
from typing import Dict, Any


class WindowsApplicationController:
    """Windows application launch and lifecycle manager (PowerShell / start)."""

    @staticmethod
    def open_application(app_name: str) -> Dict[str, Any]:
        try:
            cmd = f'start "" "{app_name}"'
            subprocess.Popen(cmd, shell=True)
            return {"success": True, "message": f"Started {app_name} on Windows."}
        except Exception as e:
            return {"success": False, "message": f"Failed to start {app_name}: {str(e)}"}

    @staticmethod
    def close_application(app_name: str) -> Dict[str, Any]:
        try:
            exe_name = app_name if app_name.endswith(".exe") else f"{app_name}.exe"
            res = subprocess.run(["taskkill", "/IM", exe_name, "/F"], capture_output=True, text=True)
            return {
                "success": res.returncode == 0,
                "message": f"Closed {exe_name}." if res.returncode == 0 else f"Could not close {exe_name}."
            }
        except Exception as e:
            return {"success": False, "message": str(e)}
