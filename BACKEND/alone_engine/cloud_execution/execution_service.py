"""Vercel Cloud Execution Service — bounded serverless task context & lifecycle emitter."""
from dataclasses import dataclass
from typing import Any, Dict, List, Optional
import uuid


@dataclass
class ExecutionContext:
    task_id: str
    user_id: str
    repository: str
    branch: str
    correlation_id: str
    alone_conversation_id: Optional[str] = None


def build_execution_context(
    task_id: str,
    user_id: str,
    repository: str,
    branch: str,
    alone_conversation_id: Optional[str] = None,
) -> ExecutionContext:
    return ExecutionContext(
        task_id=task_id,
        user_id=user_id,
        repository=repository,
        branch=branch,
        correlation_id=f"corr_{uuid.uuid4().hex[:12]}",
        alone_conversation_id=alone_conversation_id,
    )


async def emit_lifecycle_states(
    orchestrator: Any,
    ctx: ExecutionContext,
    states: List[str],
) -> None:
    """Persists bounded lifecycle transitions to Supabase without blocking execution."""
    try:
        events = [
            {
                "event_type": "lifecycle.state",
                "message": f"[{ctx.correlation_id}] {s} ({ctx.repository}@{ctx.branch})",
            }
            for s in states
        ]
        await orchestrator.ingest_worker_events(task_id=ctx.task_id, events=events)
    except Exception:
        pass
