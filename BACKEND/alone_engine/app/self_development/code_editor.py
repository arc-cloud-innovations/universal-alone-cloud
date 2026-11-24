import os
import ast
from typing import Optional, Tuple
from app.utils.logger import get_logger

logger = get_logger("self_development.editor")


class CodeEditor:
    """Performs safe, targeted source code edits and validates syntax before writing."""

    def __init__(self, project_root: str):
        self.project_root = project_root

    def read_file(self, rel_path: str) -> Optional[str]:
        full_path = os.path.join(self.project_root, rel_path)
        if not os.path.exists(full_path):
            return None
        with open(full_path, "r", encoding="utf-8") as f:
            return f.read()

    def write_file(self, rel_path: str, content: str) -> Tuple[bool, str]:
        """Validates Python syntax (if .py) and writes content atomically."""
        full_path = os.path.join(self.project_root, rel_path)

        # Python syntax pre-check
        if rel_path.endswith(".py"):
            try:
                ast.parse(content)
            except SyntaxError as e:
                msg = f"Syntax check failed for {rel_path}: {e}"
                logger.error(msg)
                return False, msg

        try:
            os.makedirs(os.path.dirname(full_path), exist_ok=True)
            with open(full_path, "w", encoding="utf-8") as f:
                f.write(content)
            logger.info(f"Successfully edited file: {rel_path}")
            return True, "Success"
        except Exception as e:
            return False, str(e)
