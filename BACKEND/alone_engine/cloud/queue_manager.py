"""ALONE Cloud — Durable Command Queue & Delivery Outbox Manager."""

import time
import uuid
from datetime import datetime, timedelta, timezone
from typing import Any, Dict, Optional
from cloud.supabase_client import SupabaseServiceClient


class DurableQueueManager:
    """Manages idempotent queueing, visibility timeouts, retries, and delivery outbox."""

    def __init__(self, db: SupabaseServiceClient):
        self.db = db

    async def find_by_idempotency_key(self, user_id: str, idempotency_key: str) -> Optional[Dict[str, Any]]:
        if not idempotency_key:
            return None
        rows = await self.db.select(
            "automation_tasks",
            f"user_id=eq.{user_id}&idempotency_key=eq.{idempotency_key}&limit=1",
        )
        return rows[0] if rows else None

    async def enqueue_task(self, task_row: Dict[str, Any]) -> Dict[str, Any]:
        inserted = await self.db.insert("automation_tasks", task_row)
        task = inserted[0] if inserted else task_row
        await self.record_outbox(
            task_id=task["task_id"],
            target="WORKER",
            payload={"task_id": task["task_id"], "goal": task.get("goal"), "priority": task.get("priority", 5)},
        )
        return task

    async def record_outbox(self, task_id: str, target: str, payload: Dict[str, Any]) -> None:
        row = {
            "outbox_id": f"obx_{uuid.uuid4().hex[:16]}",
            "task_id": task_id,
            "target": target,
            "payload": payload,
            "status": "PENDING",
            "attempts": 0,
        }
        try:
            await self.db.insert("delivery_outbox", row)
        except Exception:
            # Outbox table may not exist prior to migration 20261146; fail gracefully
            pass

    async def claim_next_task(
        self,
        worker_id: str,
        connection_id: Optional[str] = None,
        visibility_timeout_sec: int = 120,
    ) -> Optional[Dict[str, Any]]:
        """Fetches highest-priority QUEUED/PENDING/CREATED/RETRYING task and atomically claims it."""
        rows = await self.db.select(
            "automation_tasks",
            "status=in.(QUEUED,PENDING,CREATED,RETRYING)&order=priority.desc,created_at_ms.asc&limit=1",
        )
        if not rows:
            return None

        candidate = rows[0]
        task_id = candidate["task_id"]
        now_ms = int(time.time() * 1000)
        vis_until = (datetime.now(timezone.utc) + timedelta(seconds=visibility_timeout_sec)).isoformat()

        patch = {
            "status": "DISPATCHING",
            "assigned_worker_id": worker_id,
            "connection_id": connection_id,
            "visibility_timeout_at": vis_until,
            "updated_at_ms": now_ms,
        }
        claimed = await self.db.update(
            "automation_tasks",
            f"task_id=eq.{task_id}&status=in.(QUEUED,PENDING,CREATED,RETRYING)",
            patch,
        )
        return claimed[0] if claimed else None

    async def schedule_retry_or_dead_letter(self, task: Dict[str, Any], error_msg: str) -> str:
        retry_count = int(task.get("retry_count", 0)) + 1
        max_retries = int(task.get("max_retries", 3))
        now_ms = int(time.time() * 1000)

        new_status = "RETRYING" if retry_count <= max_retries else "FAILED"
        await self.db.update(
            "automation_tasks",
            f"task_id=eq.{task['task_id']}",
            {
                "status": new_status,
                "retry_count": retry_count,
                "error_message": error_msg[:1000],
                "visibility_timeout_at": None,
                "updated_at_ms": now_ms,
            },
        )
        return new_status
