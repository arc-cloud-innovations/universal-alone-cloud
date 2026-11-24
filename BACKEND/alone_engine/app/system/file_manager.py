import os
from typing import List, Dict, Any
from app.utils.logger import get_logger

logger = get_logger("file_manager")


class FileManager:
    """Safe local file search and inspection manager."""

    @staticmethod
    def search_files(query: str, root_dir: str = ".", max_results: int = 20) -> List[Dict[str, Any]]:
        results: List[Dict[str, Any]] = []
        lower_query = query.lower()
        root_path = os.path.abspath(os.path.expanduser(root_dir))

        for dirpath, dirnames, filenames in os.walk(root_path):
            # Skip hidden and cache folders
            dirnames[:] = [d for d in dirnames if not d.startswith(".") and d not in ("node_modules", "venv", "__pycache__", ".venv")]
            
            for f in filenames:
                if lower_query in f.lower():
                    full_path = os.path.join(dirpath, f)
                    try:
                        stat = os.stat(full_path)
                        results.append({
                            "name": f,
                            "path": full_path,
                            "size_bytes": stat.st_size,
                            "modified": stat.st_mtime
                        })
                        if len(results) >= max_results:
                            return results
                    except OSError:
                        continue
        return results
