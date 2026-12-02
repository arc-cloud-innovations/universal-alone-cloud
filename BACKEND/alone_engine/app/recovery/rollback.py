"""
ALONE — Rollback Manager
Tracks compensatory actions and rolls back reversible system modifications upon catastrophic failure.
"""

import os
import shutil
from typing import List, Callable, Optional
from app.utils.logger import get_logger

logger = get_logger("recovery.rollback")


class CompensatoryAction:
    def __init__(self, description: str, undo_fn: Callable[[], bool]):
        self.description = description
        self.undo_fn = undo_fn


class RollbackManager:
    """Maintains a stack of undo operations for transactional task safety."""

    def __init__(self):
        self._stack: List[CompensatoryAction] = []

    def register_created_file(self, file_path: str):
        def undo():
            if os.path.exists(file_path):
                os.remove(file_path)
                logger.info(f"Rollback: Removed created file {file_path}")
                return True
            return False
        self._stack.append(CompensatoryAction(f"Delete file {file_path}", undo))

    def register_created_folder(self, folder_path: str):
        def undo():
            if os.path.exists(folder_path):
                shutil.rmtree(folder_path)
                logger.info(f"Rollback: Removed created folder {folder_path}")
                return True
            return False
        self._stack.append(CompensatoryAction(f"Delete directory {folder_path}", undo))

    def rollback_all(self) -> int:
        """Executes all registered compensatory undo operations in reverse order."""
        count = 0
        while self._stack:
            action = self._stack.pop()
            try:
                logger.warning(f"Executing rollback action: {action.description}")
                if action.undo_fn():
                    count += 1
            except Exception as e:
                logger.error(f"Rollback action '{action.description}' failed: {e}")
        return count

    def commit(self):
        """Clears undo stack when a task completes successfully."""
        self._stack.clear()
