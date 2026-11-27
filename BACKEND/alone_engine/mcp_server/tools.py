"""ALONE MCP Tool Registry — 14 Real Backend Tools Delegating to Existing ALONE Services."""

import time
import uuid
from typing import Any, Dict, List
from fastapi import HTTPException

from cloud.supabase_client import SupabaseServiceClient
from orchestration.task_orchestrator import CloudTaskOrchestrator
from mcp_server.auth import require_scope
from monitoring.execution_logs import log_structured

try:
    from api.v1.rag_services import RAGService
except Exception:
    RAGService = None


MCP_TOOLS_CATALOG: List[Dict[str, Any]] = [
    {
        "name": "alone_get_profile",
        "description": "Retrieve the authenticated ALONE user's profile and identity context.",
        "scope": "alone.profile.read",
        "inputSchema": {"type": "object", "properties": {}, "additionalProperties": False},
    },
    {
        "name": "alone_get_project_context",
        "description": "Retrieve authorized ALONE workspaces and project metadata for the user.",
        "scope": "alone.profile.read",
        "inputSchema": {
            "type": "object",
            "properties": {"workspace_id": {"type": "string"}},
        },
    },
    {
        "name": "alone_get_device_status",
        "description": "Check paired Android/macOS devices and active Antigravity bridge connections.",
        "scope": "alone.devices.read",
        "inputSchema": {"type": "object", "properties": {}},
    },
    {
        "name": "alone_search_memory",
        "description": "Search the user's authorized ALONE Neural RAG vector memories.",
        "scope": "alone.memory.read",
        "inputSchema": {
            "type": "object",
            "properties": {
                "query": {"type": "string"},
                "limit": {"type": "integer", "minimum": 1, "maximum": 25},
            },
            "required": ["query"],
        },
    },
    {
        "name": "alone_create_task",
        "description": "Create a unified ALONE automation task visible to Android and Antigravity.",
        "scope": "alone.tasks.write",
        "inputSchema": {
            "type": "object",
            "properties": {
                "goal": {"type": "string"},
                "project_id": {"type": "string"},
                "branch_name": {"type": "string"},
                "idempotency_key": {"type": "string"},
            },
            "required": ["goal"],
        },
    },
    {
        "name": "alone_get_task",
        "description": "Retrieve a single task, its sequenced events, approvals, and artifacts.",
        "scope": "alone.tasks.read",
        "inputSchema": {
            "type": "object",
            "properties": {"task_id": {"type": "string"}},
            "required": ["task_id"],
        },
    },
    {
        "name": "alone_list_tasks",
        "description": "List recent ALONE automation tasks owned by the authenticated user.",
        "scope": "alone.tasks.read",
        "inputSchema": {
            "type": "object",
            "properties": {"limit": {"type": "integer", "minimum": 1, "maximum": 50}},
        },
    },
    {
        "name": "alone_update_task",
        "description": "Update task status and emit a sequenced progress event to ALONE Android.",
        "scope": "alone.tasks.write",
        "inputSchema": {
            "type": "object",
            "properties": {
                "task_id": {"type": "string"},
                "status": {"type": "string"},
                "message": {"type": "string"},
                "sequence_number": {"type": "integer"},
            },
            "required": ["task_id", "message"],
        },
    },
    {
        "name": "alone_send_message",
        "description": "Send a structured assistant/IDE message into the unified task event stream.",
        "scope": "alone.messages.write",
        "inputSchema": {
            "type": "object",
            "properties": {
                "task_id": {"type": "string"},
                "message": {"type": "string"},
            },
            "required": ["task_id", "message"],
        },
    },
    {
        "name": "alone_notify_user",
        "description": "Emit a user-facing notification event delivered via Supabase Realtime to Android.",
        "scope": "alone.messages.write",
        "inputSchema": {
            "type": "object",
            "properties": {
                "task_id": {"type": "string"},
                "title": {"type": "string"},
                "body": {"type": "string"},
            },
            "required": ["task_id", "body"],
        },
    },
    {
        "name": "alone_request_approval",
        "description": "Request explicit user authorization in ALONE Android before sensitive actions.",
        "scope": "alone.approvals.request",
        "inputSchema": {
            "type": "object",
            "properties": {
                "task_id": {"type": "string"},
                "action_type": {"type": "string"},
                "description": {"type": "string"},
                "diff_preview": {"type": "string"},
            },
            "required": ["task_id", "action_type", "description"],
        },
    },
    {
        "name": "alone_store_artifact",
        "description": "Store a task artifact (DIFF, REPORT, FILE, LOG) in ALONE Supabase.",
        "scope": "alone.artifacts.write",
        "inputSchema": {
            "type": "object",
            "properties": {
                "task_id": {"type": "string"},
                "artifact_type": {"type": "string"},
                "title": {"type": "string"},
                "file_path": {"type": "string"},
                "content_summary": {"type": "string"},
                "lines_added": {"type": "integer"},
                "lines_removed": {"type": "integer"},
            },
            "required": ["task_id", "title", "content_summary"],
        },
    },
    {
        "name": "alone_get_artifact",
        "description": "Retrieve stored artifacts for a user-owned task.",
        "scope": "alone.tasks.read",
        "inputSchema": {
            "type": "object",
            "properties": {"task_id": {"type": "string"}},
            "required": ["task_id"],
        },
    },
    {
        "name": "alone_report_completion",
        "description": "Report task completion with verification evidence to finalize task state.",
        "scope": "alone.tasks.write",
        "inputSchema": {
            "type": "object",
            "properties": {
                "task_id": {"type": "string"},
                "success": {"type": "boolean"},
                "result_summary": {"type": "string"},
                "verification": {"type": "object"},
            },
            "required": ["task_id", "success", "result_summary"],
        },
    },
]

_TOOL_SCOPES = {t["name"]: t["scope"] for t in MCP_TOOLS_CATALOG}


async def execute_mcp_tool(
    tool_name: str,
    arguments: Dict[str, Any],
    auth_ctx: Dict[str, Any],
    db: SupabaseServiceClient,
    orchestrator: CloudTaskOrchestrator,
) -> Dict[str, Any]:
    if tool_name not in _TOOL_SCOPES:
        raise HTTPException(status_code=404, detail=f"Unknown MCP tool: {tool_name}")

    require_scope(auth_ctx, _TOOL_SCOPES[tool_name])
    user_id = auth_ctx["user_id"]
    args = arguments or {}

    if tool_name == "alone_get_profile":
        profiles = await db.select("profiles", f"id=eq.{user_id}&limit=1")
        return {"user_id": user_id, "profile": profiles[0] if profiles else {"id": user_id, "email": auth_ctx.get("email")}}

    if tool_name == "alone_get_project_context":
        ws_id = args.get("workspace_id")
        q = f"user_id=eq.{user_id}&is_authorized=eq.true"
        if ws_id:
            q += f"&workspace_id=eq.{ws_id}"
        workspaces = await db.select("agent_workspaces", q)
        projects = await db.select("automation_projects", f"user_id=eq.{user_id}")
        return {"workspaces": workspaces, "projects": projects}

    if tool_name == "alone_get_device_status":
        devices = await db.select("authorized_devices", f"user_id=eq.{user_id}")
        conns = await db.select("agent_connections", f"user_id=eq.{user_id}&order=last_heartbeat_at.desc&limit=5")
        return {"authorized_devices": devices, "agent_connections": conns}

    if tool_name == "alone_search_memory":
        query = str(args.get("query", "")).strip()
        if not query:
            raise HTTPException(status_code=400, detail="query is required")
        limit = int(args.get("limit", 10))
        if RAGService is None:
            return {"count": 0, "memories": []}
        res = RAGService.history(user_id=user_id, query=query, limit=limit)
        return res.model_dump() if hasattr(res, "model_dump") else dict(res)

    if tool_name == "alone_create_task":
        goal = str(args.get("goal", "")).strip()
        if not goal:
            raise HTTPException(status_code=400, detail="goal is required")
        return await orchestrator.submit_task(
            user_id=user_id,
            goal=goal,
            project_id=args.get("project_id", "alone-core"),
            branch_name=args.get("branch_name", "main"),
            idempotency_key=args.get("idempotency_key"),
            trigger_source="ANTIGRAVITY_MCP",
        )

    if tool_name == "alone_get_task":
        return await orchestrator.get_task_with_catchup(args["task_id"], user_id)

    if tool_name == "alone_list_tasks":
        limit = int(args.get("limit", 20))
        tasks = await db.select("automation_tasks", f"user_id=eq.{user_id}&order=created_at_ms.desc&limit={limit}")
        return {"tasks": tasks}

    if tool_name in ("alone_update_task", "alone_send_message", "alone_notify_user"):
        task_id = args["task_id"]
        # Enforce task ownership before writing events
        await orchestrator.get_task_with_catchup(task_id, user_id)
        ev_type = {
            "alone_update_task": "task.progress",
            "alone_send_message": "IDE_AGENT",
            "alone_notify_user": "USER_NOTIFICATION",
        }[tool_name]
        msg = args.get("message") or args.get("body") or ""
        seq = int(args.get("sequence_number", 0))
        res = await orchestrator.ingest_worker_events(
            task_id,
            [{"sequence_number": seq, "event_type": ev_type, "message": msg, "data": {"title": args.get("title")}}],
        )
        if tool_name == "alone_update_task" and args.get("status"):
            await db.update("automation_tasks", f"task_id=eq.{task_id}&user_id=eq.{user_id}", {"status": args["status"], "updated_at_ms": int(time.time() * 1000)})
        return {"success": True, **res}

    if tool_name == "alone_request_approval":
        task_id = args["task_id"]
        await orchestrator.get_task_with_catchup(task_id, user_id)
        apr = await orchestrator.request_approval(
            task_id=task_id,
            action_type=args["action_type"],
            description=args["description"],
            diff_preview=args.get("diff_preview"),
        )
        return {"approval": apr}

    if tool_name == "alone_store_artifact":
        task_id = args["task_id"]
        await orchestrator.get_task_with_catchup(task_id, user_id)
        row = {
            "artifact_id": f"art_{uuid.uuid4().hex[:12]}",
            "task_id": task_id,
            "user_id": user_id,
            "artifact_type": args.get("artifact_type", "REPORT"),
            "title": args["title"][:255],
            "file_path": args.get("file_path"),
            "content_summary": str(args["content_summary"])[:4000],
            "lines_added": int(args.get("lines_added", 0)),
            "lines_removed": int(args.get("lines_removed", 0)),
        }
        inserted = await db.insert("automation_artifacts", row)
        return {"artifact": inserted[0] if inserted else row}

    if tool_name == "alone_get_artifact":
        task_id = args["task_id"]
        await orchestrator.get_task_with_catchup(task_id, user_id)
        arts = await db.select("automation_artifacts", f"task_id=eq.{task_id}")
        return {"artifacts": arts}

    if tool_name == "alone_report_completion":
        task_id = args["task_id"]
        await orchestrator.get_task_with_catchup(task_id, user_id)
        verification = args.get("verification") or {"passed": bool(args["success"]), "build_passed": bool(args["success"])}
        task = await orchestrator.complete_task_with_verification(
            task_id=task_id,
            success=bool(args["success"]),
            result_summary=args["result_summary"],
            verification=verification,
        )
        return {"task": task}

    log_structured("mcp_tool_executed", user_id=user_id, extra={"tool": tool_name})
    return {}
