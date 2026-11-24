import os
from typing import Optional
from app.utils.logger import get_logger

logger = get_logger("self_development.locator")


class ProjectLocator:
    """Discovers and rigorously verifies the trusted ALONE project root directory."""

    REQUIRED_SIGNATURES = [
        "pyproject.toml",
        "app/core/assistant.py",
        "app/main.py",
        "config/settings.py"
    ]

    @classmethod
    def locate_trusted_project(cls, start_path: Optional[str] = None) -> Optional[str]:
        """Locates and validates the ALONE codebase root directory."""
        candidates = []
        
        # 1. Check provided start path or current working directory
        if start_path and os.path.exists(start_path):
            candidates.append(os.path.abspath(start_path))
        
        candidates.append(os.path.abspath(os.getcwd()))

        # 2. Walk up from current file location
        current_dir = os.path.dirname(os.path.abspath(__file__))
        for _ in range(5):
            candidates.append(current_dir)
            parent = os.path.dirname(current_dir)
            if parent == current_dir:
                break
            current_dir = parent

        # 3. Verify each candidate against required ALONE project signatures
        for candidate in candidates:
            if cls._verify_identity(candidate):
                logger.info(f"Verified trusted ALONE project directory at: {candidate}")
                return candidate

        logger.error("Could not locate a verified ALONE project directory.")
        return None

    @classmethod
    def _verify_identity(cls, path: str) -> bool:
        if not os.path.isdir(path):
            return False

        # Verify essential files
        for sig in cls.REQUIRED_SIGNATURES:
            if not os.path.exists(os.path.join(path, sig)):
                return False

        # Verify pyproject.toml contains ALONE project metadata
        try:
            pyproject_path = os.path.join(path, "pyproject.toml")
            with open(pyproject_path, "r", encoding="utf-8") as f:
                content = f.read()
                if 'name = "alone-ai"' in content or "ALONE" in content:
                    return True
        except Exception:
            return False

        return False
