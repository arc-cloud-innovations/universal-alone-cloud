#!/usr/bin/env python3
"""Official stdio MCP server for ALONE Antigravity Bridge (`alone-bridge-mcp`)."""

import json
import os
import sys
from pathlib import Path
from typing import Any, Dict, Optional

BRIDGE_ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(BRIDGE_ROOT))

from src.core.bridge_core import AloneAntigravityBridgeCore  # noqa: E402
from src.events.event_manager import ExecutionEvent  # noqa: E402
from src.tasks.task_manager import TaskLifecycleState  # noqa: E402

TOOLS = [
    {"name": "alone_get_task", "description": "Fetch an ALONE task by task_id (or 'latest' for next pending task).", "inputSchema": {"type": "object", "properties": {"task_id": {"type": "string"}}, "required": ["task_id"]}},
    {"name": "alone_get_project_context", "description": "Fetch ALONE Bridge diagnostics, live Vercel backend health, and environment context.", "inputSchema": {"type": "object", "properties": {}}},
    {"name": "alone_get_repository_context", "description": "Fetch authorized GitHub repository context without exposing credentials.", "inputSchema": {"type": "object", "properties": {"task_id": {"type": "string"}}, "required": ["task_id"]}},
    {"name": "alone_get_conversation_history", "description": "Fetch linked ALONE/Antigravity conversation history.", "inputSchema": {"type": "object", "properties": {"alone_conversation_id": {"type": "string"}}, "required": ["alone_conversation_id"]}},
    {"name": "alone_update_task_status", "description": "Update task lifecycle state.", "inputSchema": {"type": "object", "properties": {"task_id": {"type": "string"}, "status": {"type": "string"}}, "required": ["task_id", "status"]}},
    {"name": "alone_publish_agent_event", "description": "Publish an execution event to ALONE.", "inputSchema": {"type": "object", "properties": {"task_id": {"type": "string"}, "event_type": {"type": "string"}, "message": {"type": "string"}}, "required": ["task_id", "event_type", "message"]}},
    {"name": "alone_submit_execution_result", "description": "Submit final verified execution result to ALONE.", "inputSchema": {"type": "object", "properties": {"task_id": {"type": "string"}, "summary": {"type": "string"}}, "required": ["task_id", "summary"]}},
    {"name": "alone_request_user_approval", "description": "Request explicit Yes/No approval from ALONE user for HIGH/CRITICAL operations.", "inputSchema": {"type": "object", "properties": {"task_id": {"type": "string"}, "description": {"type": "string"}}, "required": ["task_id", "description"]}},
]


class AloneBridgeMCPServer:
    def __init__(self) -> None:
        allowed = [r.strip() for r in os.getenv("ALONE_ALLOWED_REPOS", "").split(",") if r.strip()]
        self.core = AloneAntigravityBridgeCore(allowed_repositories=allowed)
        self.core.connection.diagnostics.mcp_connected = True

    def _try_post_backend(self, path: str, payload: Dict[str, Any]) -> Optional[Dict[str, Any]]:
        if not self.core.connection.has_credentials():
            return None
        try:
            return self.core.connection.post_signed(path, payload)
        except Exception as exc:
            self.core.connection.diagnostics.record_error(f"Backend {path} failed: {exc}")
            return None

    def _try_get_backend(self, path: str) -> Optional[Dict[str, Any]]:
        if not self.core.connection.has_credentials():
            return None
        try:
            return self.core.connection.get_json(path)
        except Exception as exc:
            self.core.connection.diagnostics.record_error(f"Backend GET {path} failed: {exc}")
            return None

    def handle_request(self, req: Dict[str, Any]) -> Dict[str, Any]:
        method = req.get("method", "")
        req_id = req.get("id")
        params = req.get("params") or {}

        if method == "initialize":
            return {"jsonrpc": "2.0", "id": req_id, "result": {"protocolVersion": "2024-11-05", "serverInfo": {"name": "alone-bridge-mcp", "version": "1.0.0"}, "capabilities": {"tools": {}}}}
        if method == "tools/list":
            return {"jsonrpc": "2.0", "id": req_id, "result": {"tools": TOOLS}}
        if method == "tools/call":
            name = params.get("name", "")
            args = params.get("arguments") or {}
            res = self._call_tool(name, args)
            return {"jsonrpc": "2.0", "id": req_id, "result": {"content": [{"type": "text", "text": json.dumps(res)}]}}
        return {"jsonrpc": "2.0", "id": req_id, "error": {"code": -32601, "message": f"Method not found: {method}"}}

    def _call_tool(self, name: str, args: Dict[str, Any]) -> Dict[str, Any]:
        if name == "alone_get_project_context":
            backend_ok = self.core.connection.validate_service_identity()
            report = self.core.diagnostics_report()
            report["backend_url"] = self.core.connection.backend_url
            report["backend_reachable"] = backend_ok
            return report

        if name == "alone_get_task":
            tid = args["task_id"]
            t = self.core.tasks.get_task(tid)
            if t:
                return {"task_id": t.task_id, "state": t.state.value, "repository": t.repository_name, "branch": t.branch_name, "goal": t.description}
            remote = self._try_get_backend("/v1/cloud/worker/tasks/pending" if tid == "latest" else f"/v1/cloud/tasks/{tid}")
            return remote if remote is not None else {"error": "not_found"}

        if name == "alone_get_repository_context":
            tid = args["task_id"]
            t = self.core.tasks.get_task(tid)
            if t:
                return {"repository": t.repository_name, "branch": t.branch_name}
            remote = self._try_get_backend(f"/v1/cloud/tasks/{tid}")
            if isinstance(remote, dict):
                return self.core.repos.sanitize_context_payload({
                    "repository": remote.get("repository") or remote.get("project_id", ""),
                    "branch": remote.get("branch_name", "main"),
                    "task_id": tid,
                })
            return {"error": "not_found"}

        if name == "alone_get_conversation_history":
            cid = args["alone_conversation_id"]
            msgs = self.core.conversations.get_alone_history(cid)
            if msgs:
                return {"messages": [{"role": m.role, "content": m.content, "task_id": m.task_id} for m in msgs]}
            remote = self._try_get_backend(f"/v1/cloud/conversations/{cid}/messages")
            return remote if remote is not None else {"messages": []}

        if name == "alone_update_task_status":
            tid = args["task_id"]
            status_val = args["status"]
            t = self.core.tasks.get_task(tid)
            state_str = self.core.tasks.transition(tid, TaskLifecycleState(status_val)).state.value if t else status_val
            remote = self._try_post_backend("/v1/cloud/worker/events", {"task_id": tid, "events": [{"event_type": "STEP_UPDATE", "message": f"State -> {state_str}"}]})
            return {"task_id": tid, "state": state_str, "synced_to_backend": remote is not None}

        if name == "alone_publish_agent_event":
            tid = args["task_id"]
            seq = len(self.core.events.list_events(tid)) + 1
            ev = ExecutionEvent(event_id=f"ev_{tid}_{seq}", task_id=tid, sequence_number=seq, event_type=args["event_type"], message=args["message"])
            published = self.core.publish_event(ev)
            remote = self._try_post_backend("/v1/cloud/worker/events", {"task_id": tid, "events": [{"sequence_number": seq, "event_type": args["event_type"], "message": args["message"]}]})
            return {"published": published, "synced_to_backend": remote is not None}

        if name == "alone_request_user_approval":
            tid = args["task_id"]
            t = self.core.tasks.get_task(tid)
            state_str = self.core.tasks.transition(tid, TaskLifecycleState.WAITING_FOR_APPROVAL).state.value if t else TaskLifecycleState.WAITING_FOR_APPROVAL.value
            remote = self._try_post_backend("/v1/cloud/worker/approvals", {"task_id": tid, "action_type": "USER_CONFIRMATION", "description": args["description"]})
            return {"task_id": tid, "state": state_str, "synced_to_backend": remote is not None}

        if name == "alone_submit_execution_result":
            tid = args["task_id"]
            t = self.core.tasks.get_task(tid)
            state_str = self.core.tasks.transition(tid, TaskLifecycleState.COMPLETED).state.value if t else TaskLifecycleState.COMPLETED.value
            remote = self._try_post_backend("/v1/cloud/worker/complete", {"task_id": tid, "status": "COMPLETED", "result_summary": args["summary"]})
            return {"task_id": tid, "state": state_str, "summary": args["summary"], "synced_to_backend": remote is not None}

        return {"error": f"Unknown tool: {name}"}


def main() -> None:
    srv = AloneBridgeMCPServer()
    for line in sys.stdin:
        line = line.strip()
        if not line:
            continue
        resp = srv.handle_request(json.loads(line))
        sys.stdout.write(json.dumps(resp) + "\n")
        sys.stdout.flush()


if __name__ == "__main__":
    main()
