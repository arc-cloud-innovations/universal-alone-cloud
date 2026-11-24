import os
import subprocess
from typing import Dict, Any, List
from app.system.file_manager import FileManager
from app.utils.logger import get_logger

logger = get_logger("agent.macos.files")


class MacOSFileController:
    """Manages file searches, reveals in Finder, and local path operations on macOS."""

    @staticmethod
    def search_files(query: str, root_dir: str = "~", max_results: int = 15) -> Dict[str, Any]:
        results = FileManager.search_files(query=query, root_dir=root_dir, max_results=max_results)
        return {
            "success": True,
            "count": len(results),
            "files": results
        }

    @staticmethod
    def reveal_in_finder(path: str) -> Dict[str, Any]:
        """Reveals a file or folder in Finder."""
        resolved = os.path.abspath(os.path.expanduser(path))
        if not os.path.exists(resolved):
            return {"success": False, "message": f"Path '{path}' does not exist."}
        try:
            subprocess.run(["open", "-R", resolved], check=True, timeout=3)
            return {"success": True, "message": f"Revealed {path} in Finder."}
        except Exception as e:
            return {"success": False, "message": f"Failed to reveal in Finder: {str(e)}"}
