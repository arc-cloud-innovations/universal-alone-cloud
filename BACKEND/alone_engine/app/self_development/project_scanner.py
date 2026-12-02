import os
from typing import Dict, List, Any
from app.utils.logger import get_logger

logger = get_logger("self_development.scanner")


class ProjectScanner:
    """Scans and categorizes the ALONE project architecture."""

    def __init__(self, project_root: str):
        self.project_root = project_root

    def scan(self) -> Dict[str, Any]:
        """Performs a comprehensive scan of the codebase modules."""
        logger.info(f"Scanning ALONE project architecture at: {self.project_root}")
        scan_data = {
            "core": self._list_python_files("app/core"),
            "ai": self._list_python_files("app/ai"),
            "voice": self._list_python_files("app/voice"),
            "wake": self._list_python_files("app/wake"),
            "system": self._list_python_files("app/system"),
            "tools": self._list_python_files("app/tools"),
            "security": self._list_python_files("app/security"),
            "verification": self._list_python_files("app/verification"),
            "agents": self._list_python_files("app/agents"),
            "self_development": self._list_python_files("app/self_development"),
            "database": self._list_python_files("app/database"),
            "api": self._list_python_files("app/api"),
            "tests": self._list_python_files("tests"),
            "scripts": self._list_python_files("scripts"),
            "docs": self._list_files("docs"),
        }
        total_files = sum(len(v) for v in scan_data.values())
        scan_data["total_files_scanned"] = total_files
        return scan_data

    def scan_subsystem(self, subsystem_name: str) -> List[str]:
        """Scans a specific subsystem directory (e.g. 'wake', 'command', 'tools')."""
        mapping = {
            "wake": "app/wake",
            "voice": "app/voice",
            "tools": "app/tools",
            "command": "app/core",
            "ai": "app/ai",
            "security": "app/security",
            "system": "app/system",
            "agents": "app/agents",
        }
        rel_path = mapping.get(subsystem_name.lower(), f"app/{subsystem_name.lower()}")
        return self._list_python_files(rel_path)

    def _list_python_files(self, rel_dir: str) -> List[str]:
        full_dir = os.path.join(self.project_root, rel_dir)
        files: List[str] = []
        if not os.path.exists(full_dir):
            return files
        for root, _, filenames in os.walk(full_dir):
            if "__pycache__" in root:
                continue
            for f in filenames:
                if f.endswith(".py"):
                    rel = os.path.relpath(os.path.join(root, f), self.project_root)
                    files.append(rel)
        return sorted(files)

    def _list_files(self, rel_dir: str) -> List[str]:
        full_dir = os.path.join(self.project_root, rel_dir)
        files: List[str] = []
        if not os.path.exists(full_dir):
            return files
        for root, _, filenames in os.walk(full_dir):
            for f in filenames:
                rel = os.path.relpath(os.path.join(root, f), self.project_root)
                files.append(rel)
        return sorted(files)
