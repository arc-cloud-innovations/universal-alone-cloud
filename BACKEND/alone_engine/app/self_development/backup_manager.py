import os
import shutil
import time
from typing import List, Optional
from app.utils.logger import get_logger

logger = get_logger("self_development.backup")


class BackupManager:
    """Creates file checkpoints and restores backups upon test/verification failures."""

    def __init__(self, project_root: str):
        self.project_root = project_root
        self.checkpoint_dir = os.path.join(project_root, ".checkpoints")
        os.makedirs(self.checkpoint_dir, exist_ok=True)
        self._last_checkpoint_id: Optional[str] = None

    def create_checkpoint(self, files_to_backup: List[str]) -> str:
        """Stores snapshots of specified files before modification."""
        checkpoint_id = f"chk_{int(time.time())}"
        target_checkpoint = os.path.join(self.checkpoint_dir, checkpoint_id)
        os.makedirs(target_checkpoint, exist_ok=True)

        for rel_path in files_to_backup:
            full_src = os.path.join(self.project_root, rel_path)
            if os.path.exists(full_src):
                full_dst = os.path.join(target_checkpoint, rel_path)
                os.makedirs(os.path.dirname(full_dst), exist_ok=True)
                shutil.copy2(full_src, full_dst)
                logger.debug(f"Backed up: {rel_path} -> {target_checkpoint}")

        self._last_checkpoint_id = checkpoint_id
        logger.info(f"Created checkpoint: {checkpoint_id} ({len(files_to_backup)} files)")
        return checkpoint_id

    def restore_checkpoint(self, checkpoint_id: Optional[str] = None) -> bool:
        """Restores files from a specified checkpoint."""
        target_id = checkpoint_id or self._last_checkpoint_id
        if not target_id:
            logger.warning("No checkpoint available to restore.")
            return False

        target_dir = os.path.join(self.checkpoint_dir, target_id)
        if not os.path.exists(target_dir):
            logger.error(f"Checkpoint directory {target_dir} not found.")
            return False

        logger.warning(f"ROLLBACK: Restoring files from checkpoint {target_id}...")
        for root, _, files in os.walk(target_dir):
            for f in files:
                src_file = os.path.join(root, f)
                rel_path = os.path.relpath(src_file, target_dir)
                dst_file = os.path.join(self.project_root, rel_path)
                os.makedirs(os.path.dirname(dst_file), exist_ok=True)
                shutil.copy2(src_file, dst_file)
                logger.info(f"Restored file: {rel_path}")

        logger.info(f"Rollback to checkpoint {target_id} successfully completed.")
        return True

    @property
    def latest_checkpoint(self) -> Optional[str]:
        return self._last_checkpoint_id
