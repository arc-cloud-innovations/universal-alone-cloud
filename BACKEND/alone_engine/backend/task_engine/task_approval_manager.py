"""Approval Manager for ALONE Cloud Automation.
Manages approval requests, security boundaries, and user authorizations
for sensitive GitHub operations (file edits, commits, PR creation).
"""

import logging
from typing import Dict, Any, Optional
from datetime import datetime, timedelta, timezone

logger = logging.getLogger("alone.task_approval")


class TaskApprovalManager:
    """Enforces human-in-the-loop approval policies for sensitive operations."""

    def __init__(self, db_module=None):
        if db_module:
            self.db = db_module
        else:
            from ..github import supabase_db
            self.db = supabase_db

    async def create_approval_request(
        self,
        task_id: str,
        user_id: str,
        action_name: str,
        target_repository: str,
        operation_scope: str,
        risk_level: str = "HIGH",
        planned_changes: Optional[Dict[str, Any]] = None,
        expires_in_hours: int = 24
    ) -> Dict[str, Any]:
        """Creates a pending approval record bound to task and user."""
        now = datetime.now(timezone.utc)
        expires_at = (now + timedelta(hours=expires_in_hours)).isoformat()

        record = {
            "task_id": task_id,
            "user_id": user_id,
            "action_name": action_name,
            "target_repository": target_repository,
            "operation_scope": operation_scope,
            "risk_level": risk_level,
            "planned_changes": planned_changes or {},
            "approval_status": "PENDING",
            "expires_at": expires_at,
            "created_at": now.isoformat()
        }

        try:
            res = await self.db.db_insert("github_task_approvals", record)
            if res and isinstance(res, list) and len(res) > 0:
                return res[0]
        except Exception as e:
            logger.warning(f"Could not insert approval record into Supabase: {e}")

        return record

    async def get_pending_approval(self, task_id: str) -> Optional[Dict[str, Any]]:
        """Retrieves active pending approval for a task."""
        try:
            records = await self.db.db_select(
                "github_task_approvals",
                {"task_id": task_id, "approval_status": "PENDING"}
            )
            if records and len(records) > 0:
                # Check expiration
                rec = records[0]
                exp = datetime.fromisoformat(rec["expires_at"].replace("Z", "+00:00"))
                if datetime.now(timezone.utc) > exp:
                    rec["approval_status"] = "EXPIRED"
                return rec
        except Exception as e:
            logger.warning(f"Error querying task approvals: {e}")
        return None

    async def process_decision(
        self,
        task_id: str,
        user_id: str,
        approved: bool,
        reason: Optional[str] = None
    ) -> bool:
        """Processes user approval or rejection decision."""
        status = "APPROVED" if approved else "REJECTED"
        now_iso = datetime.now(timezone.utc).isoformat()

        try:
            await self.db.db_update(
                "github_task_approvals",
                {"task_id": task_id, "user_id": user_id, "approval_status": "PENDING"},
                {
                    "approval_status": status,
                    "reason": reason or "",
                    "decided_at": now_iso
                }
            )
        except Exception as e:
            logger.warning(f"Error updating task approval decision: {e}")

        # Update task approval_state in CloudTaskManager
        try:
            from ..cloud.cloud_task_manager import get_cloud_task_manager
            task_mgr = get_cloud_task_manager()
            task = await task_mgr.get_task(task_id)
            if task:
                task["approval_state"] = status
                task["updated_at"] = now_iso
                task_mgr._local_cache[task_id] = task
                task_mgr._save_cache()
        except Exception as e:
            logger.warning(f"Error updating local task approval cache: {e}")

        # Update task approval_state in DB
        try:
            await self.db.db_update(
                "github_cloud_tasks",
                {"id": task_id, "user_id": user_id},
                {"approval_state": status, "updated_at": now_iso}
            )
        except Exception as e:
            logger.warning(f"Error updating task approval state: {e}")

        logger.info(f"Task {task_id} approval decided: {status} by user {user_id}")
        return True


_approval_manager_instance: Optional[TaskApprovalManager] = None


def get_approval_manager() -> TaskApprovalManager:
    global _approval_manager_instance
    if _approval_manager_instance is None:
        _approval_manager_instance = TaskApprovalManager()
    return _approval_manager_instance
