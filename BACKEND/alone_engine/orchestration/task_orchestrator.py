"""ALONE Orchestration — Cloud Task Orchestrator, Sequenced Events, Checkpoints & Approvals."""

import time
import uuid
from datetime import datetime, timezone
from typing import Any, Dict, List, Optional
from fastapi import HTTPException
from cloud.supabase_client import SupabaseServiceClient
from cloud.queue_manager import DurableQueueManager
from orchestration.task_state_manager import can_transition
from security.policy_engine import evaluate_action_policy
from monitoring.execution_logs import log_structured


class CloudTaskOrchestrator:
    """Coordinates Android -> Supabase -> Vercel -> Antigravity lifecycle."""

    def __init__(self, db: SupabaseServiceClient):
        self.db = db
        self.queue = DurableQueueManager(db)

    async def submit_task(
        self,
        *,
        user_id: str,
        goal: str,
        project_id: str = "alone-core",
        branch_name: str = "main",
        device_id: Optional[str] = None,
        workspace_id: Optional[str] = None,
        priority: int = 5,
        idempotency_key: Optional[str] = None,
        trigger_source: str = "PHONE_CHAT",
        plan_steps: Optional[List[str]] = None,
    ) -> Dict[str, Any]:
        # 1. Idempotency check
        if idempotency_key:
            existing = await self.queue.find_by_idempotency_key(user_id, idempotency_key)
            if existing:
                return {"task": existing, "deduplicated": True}

        now_ms = int(time.time() * 1000)
        task_id = f"task_cloud_{now_ms}_{uuid.uuid4().hex[:6]}"

        task_row = {
            "task_id": task_id,
            "user_id": user_id,
            "device_id": device_id,
            "workspace_id": workspace_id or project_id,
            "project_id": project_id,
            "goal": goal.strip(),
            "branch_name": branch_name,
            "status": "QUEUED",
            "priority": max(1, min(10, priority)),
            "idempotency_key": idempotency_key,
            "retry_count": 0,
            "max_retries": 3,
            "last_sequence_number": 0,
            "trigger_source": trigger_source,
            "created_at_ms": now_ms,
            "updated_at_ms": now_ms,
        }

        created = await self.queue.enqueue_task(task_row)

        if plan_steps:
            try:
                await self.db.insert(
                    "automation_task_plans",
                    {
                        "task_id": task_id,
                        "summary": f"Execution plan for: {goal.strip()[:120]}",
                        "steps": [{"step": i + 1, "title": s} for i, s in enumerate(plan_steps)],
                        "risk_assessment": "LOW",
                        "estimated_files_count": len(plan_steps),
                        "created_at_ms": now_ms,
                    },
                )
            except Exception:
                pass

        log_structured("task_submitted", task_id=task_id, user_id=user_id)
        return {"task": created, "deduplicated": False}

    async def get_task_with_catchup(
        self, task_id: str, user_id: str, after_seq: int = 0
    ) -> Dict[str, Any]:
        rows = await self.db.select("automation_tasks", f"task_id=eq.{task_id}&limit=1")
        if not rows:
            raise HTTPException(status_code=404, detail="Task not found")
        task = rows[0]
        if task.get("user_id") and task["user_id"] != user_id:
            raise HTTPException(status_code=403, detail="Cross-user task access forbidden")

        events = await self.db.select(
            "automation_task_events",
            f"task_id=eq.{task_id}&order=timestamp_ms.asc",
        )
        if after_seq > 0:
            events = [e for e in events if (e.get("sequence_number") or 0) > after_seq]

        approvals = await self.db.select("automation_approvals", f"task_id=eq.{task_id}")
        artifacts: List[Dict[str, Any]] = []
        try:
            artifacts = await self.db.select("automation_artifacts", f"task_id=eq.{task_id}")
        except Exception:
            pass

        return {
            "task": task,
            "events": events,
            "approvals": approvals,
            "artifacts": artifacts,
        }

    async def cancel_task(self, task_id: str, user_id: str) -> Dict[str, Any]:
        rows = await self.db.select("automation_tasks", f"task_id=eq.{task_id}&limit=1")
        if not rows:
            raise HTTPException(status_code=404, detail="Task not found")
        task = rows[0]
        if task.get("user_id") and task["user_id"] != user_id:
            raise HTTPException(status_code=403, detail="Cross-user task modification forbidden")
        if not can_transition(task.get("status", "CREATED"), "CANCELLED"):
            raise HTTPException(status_code=409, detail=f"Cannot cancel task in state {task.get('status')}")

        updated = await self.db.update(
            "automation_tasks",
            f"task_id=eq.{task_id}",
            {"status": "CANCELLED", "updated_at_ms": int(time.time() * 1000)},
        )
        return updated[0] if updated else task

    async def ingest_worker_events(
        self, task_id: str, events: List[Dict[str, Any]]
    ) -> Dict[str, Any]:
        """Persists ordered events with sequence_number deduplication and state updates."""
        rows = await self.db.select("automation_tasks", f"task_id=eq.{task_id}&limit=1")
        if not rows:
            raise HTTPException(status_code=404, detail=f"Task {task_id} not found")
        task = rows[0]
        last_seq = int(task.get("last_sequence_number") or 0)
        inserted_count = 0
        max_seq = last_seq
        now_ms = int(time.time() * 1000)

        for ev in events:
            seq = int(ev.get("sequence_number", 0))
            if seq > 0 and seq <= last_seq:
                # Duplicate or already-processed sequence number
                continue

            ev_id = ev.get("event_id") or f"ev_{task_id}_{seq or uuid.uuid4().hex[:8]}"
            row = {
                "event_id": ev_id,
                "task_id": task_id,
                "sequence_number": seq if seq > 0 else None,
                "event_type": ev.get("event_type", "STEP_UPDATE"),
                "message": str(ev.get("message", ""))[:4000],
                "data": ev.get("data") or {},
                "timestamp_ms": ev.get("timestamp_ms") or now_ms,
            }
            try:
                await self.db.insert("automation_task_events", row, upsert=True)
                inserted_count += 1
                if seq > max_seq:
                    max_seq = seq
            except Exception:
                # Duplicate sequence_number constraint hit -> ignore safely
                continue

        patch: Dict[str, Any] = {"updated_at_ms": now_ms}
        if max_seq > last_seq:
            patch["last_sequence_number"] = max_seq
        if task.get("status") in ("DISPATCHING", "DELIVERED", "ACCEPTED"):
            patch["status"] = "RUNNING"
        await self.db.update("automation_tasks", f"task_id=eq.{task_id}", patch)

        return {"inserted": inserted_count, "last_sequence_number": max_seq}

    async def request_approval(
        self,
        *,
        task_id: str,
        action_type: str,
        description: str,
        diff_preview: Optional[str] = None,
    ) -> Dict[str, Any]:
        rows = await self.db.select("automation_tasks", f"task_id=eq.{task_id}&limit=1")
        if not rows:
            raise HTTPException(status_code=404, detail="Task not found")
        task = rows[0]

        _, policy_rule = evaluate_action_policy(action_type, description)
        approval_id = f"apr_{uuid.uuid4().hex[:12]}"
        now_ms = int(time.time() * 1000)

        approval_row = {
            "approval_id": approval_id,
            "task_id": task_id,
            "user_id": task.get("user_id"),
            "action_type": action_type,
            "description": description,
            "diff_preview": diff_preview,
            "status": "PENDING",
            "policy_rule": policy_rule,
            "requested_at_ms": now_ms,
        }
        created = await self.db.insert("automation_approvals", approval_row)
        await self.db.update(
            "automation_tasks",
            f"task_id=eq.{task_id}",
            {"status": "WAITING_FOR_APPROVAL", "updated_at_ms": now_ms},
        )
        return created[0] if created else approval_row

    async def resolve_approval(
        self,
        *,
        task_id: str,
        approval_id: str,
        user_id: str,
        approved: bool,
    ) -> Dict[str, Any]:
        rows = await self.db.select(
            "automation_approvals",
            f"approval_id=eq.{approval_id}&task_id=eq.{task_id}&limit=1",
        )
        if not rows:
            raise HTTPException(status_code=404, detail="Approval request not found for this task")
        apr = rows[0]
        if apr.get("user_id") and apr["user_id"] != user_id:
            raise HTTPException(status_code=403, detail="Cannot resolve another user's approval")
        if apr.get("status") != "PENDING":
            raise HTTPException(status_code=409, detail=f"Approval already resolved as {apr.get('status')}")

        expires_at = apr.get("expires_at")
        if expires_at:
            try:
                exp_dt = datetime.fromisoformat(expires_at.replace("Z", "+00:00"))
                if datetime.now(timezone.utc) > exp_dt:
                    await self.db.update("automation_approvals", f"approval_id=eq.{approval_id}", {"status": "EXPIRED"})
                    raise HTTPException(status_code=410, detail="Approval request expired")
            except HTTPException:
                raise
            except Exception:
                pass

        now_ms = int(time.time() * 1000)
        new_apr_status = "APPROVED" if approved else "REJECTED"
        updated_apr = await self.db.update(
            "automation_approvals",
            f"approval_id=eq.{approval_id}",
            {"status": new_apr_status, "resolved_at_ms": now_ms, "resolved_by": user_id},
        )

        new_task_status = "RUNNING" if approved else "CANCELLED"
        await self.db.update(
            "automation_tasks",
            f"task_id=eq.{task_id}",
            {"status": new_task_status, "updated_at_ms": now_ms},
        )
        return {"approval": updated_apr[0] if updated_apr else apr, "task_status": new_task_status}

    async def save_checkpoint(
        self,
        *,
        task_id: str,
        sequence_number: int,
        stage: str,
        agent_session_id: Optional[str],
        state_snapshot: Dict[str, Any],
        is_resumable: bool = True,
    ) -> Dict[str, Any]:
        row = {
            "checkpoint_id": f"chk_{task_id}_{sequence_number}",
            "task_id": task_id,
            "sequence_number": sequence_number,
            "stage": stage,
            "agent_session_id": agent_session_id,
            "state_snapshot": state_snapshot,
            "is_resumable": is_resumable,
        }
        inserted = await self.db.insert("automation_checkpoints", row, upsert=True)
        return inserted[0] if inserted else row

    async def complete_task_with_verification(
        self,
        *,
        task_id: str,
        success: bool,
        result_summary: str,
        verification: Dict[str, Any],
        artifacts: Optional[List[Dict[str, Any]]] = None,
        error_message: Optional[str] = None,
    ) -> Dict[str, Any]:
        """Transitions task through VERIFYING -> COMPLETED/FAILED based on actual verification evidence."""
        now_ms = int(time.time() * 1000)
        verified_passed = bool(success and verification.get("passed", False))
        final_status = "COMPLETED" if verified_passed else "FAILED"
        final_error = error_message if not verified_passed else None
        if success and not verified_passed and not final_error:
            final_error = "Verification evidence failed (build/tests/diff check did not pass)"

        # Persist verification evidence
        report_row = {
            "task_id": task_id,
            "build_passed": bool(verification.get("build_passed", verified_passed)),
            "tests_passed": int(verification.get("tests_passed", 0)),
            "tests_failed": int(verification.get("tests_failed", 0 if verified_passed else 1)),
            "tests_skipped": int(verification.get("tests_skipped", 0)),
            "test_suite_output": str(verification.get("evidence_output", result_summary))[:4000],
            "diff_lines_added": int(verification.get("diff_lines_added", 0)),
            "diff_lines_removed": int(verification.get("diff_lines_removed", 0)),
            "passed": verified_passed,
        }
        await self.db.insert("automation_verification_reports", report_row)

        # Persist artifacts if provided
        if artifacts:
            tasks = await self.db.select("automation_tasks", f"task_id=eq.{task_id}&limit=1")
            uid = tasks[0].get("user_id") if tasks else None
            for art in artifacts:
                try:
                    await self.db.insert(
                        "automation_artifacts",
                        {
                            "artifact_id": art.get("artifact_id") or f"art_{uuid.uuid4().hex[:12]}",
                            "task_id": task_id,
                            "user_id": uid,
                            "artifact_type": art.get("artifact_type", "REPORT"),
                            "title": art.get("title", "Execution Artifact")[:255],
                            "file_path": art.get("file_path"),
                            "content_summary": str(art.get("content_summary", ""))[:4000],
                            "lines_added": int(art.get("lines_added", 0)),
                            "lines_removed": int(art.get("lines_removed", 0)),
                        },
                        upsert=True,
                    )
                except Exception:
                    pass

        updated = await self.db.update(
            "automation_tasks",
            f"task_id=eq.{task_id}",
            {
                "status": final_status,
                "result_summary": result_summary[:4000],
                "error_message": final_error,
                "completed_at_ms": now_ms,
                "completed_at": datetime.now(timezone.utc).isoformat(),
                "visibility_timeout_at": None,
                "updated_at_ms": now_ms,
            },
        )
        log_structured("task_completed", task_id=task_id, extra={"status": final_status, "verified": verified_passed})
        return updated[0] if updated else {"task_id": task_id, "status": final_status}
