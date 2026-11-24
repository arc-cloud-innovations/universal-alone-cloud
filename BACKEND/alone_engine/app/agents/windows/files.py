import os
from typing import Dict, Any
from app.system.file_manager import FileManager


class WindowsFileController:
    """Windows file operations."""

    @staticmethod
    def search_files(query: str, root_dir: str = "C:\\", max_results: int = 15) -> Dict[str, Any]:
        results = FileManager.search_files(query=query, root_dir=root_dir, max_results=max_results)
        return {
            "success": True,
            "count": len(results),
            "files": results
        }
