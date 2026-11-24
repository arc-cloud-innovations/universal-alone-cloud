import sys
import importlib
from typing import List
from app.utils.logger import get_logger

logger = get_logger("self_development.reload")


class ReloadManager:
    """Manages dynamic module reload after safe verified self-updates."""

    @staticmethod
    def reload_modules(modified_files: List[str]) -> None:
        for file_path in modified_files:
            if file_path.endswith(".py"):
                # Convert file path to module name
                mod_path = file_path[:-3].replace("/", ".").replace("\\", ".")
                if mod_path in sys.modules:
                    try:
                        importlib.reload(sys.modules[mod_path])
                        logger.info(f"Dynamically reloaded module: {mod_path}")
                    except Exception as e:
                        logger.warning(f"Could not dynamic-reload {mod_path}: {e}")
