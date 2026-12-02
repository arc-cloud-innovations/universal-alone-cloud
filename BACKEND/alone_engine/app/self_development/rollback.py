from typing import Optional
from app.self_development.backup_manager import BackupManager
from app.utils.logger import get_logger

logger = get_logger("self_development.rollback")


class RollbackHandler:
    """Orchestrates automatic or user-initiated rollback to restore previous working states."""

    def __init__(self, backup_manager: BackupManager):
        self.backup_manager = backup_manager

    def execute_rollback(self, reason: str = "Test failure", checkpoint_id: Optional[str] = None) -> bool:
        logger.warning(f"Initiating rollback. Reason: {reason}")
        success = self.backup_manager.restore_checkpoint(checkpoint_id=checkpoint_id)
        if success:
            logger.info("Rollback executed cleanly. ALONE system state restored.")
        else:
            logger.critical("Rollback failed! Checkpoint could not be restored.")
        return success
