#!/usr/bin/env python3
"""Official stdio MCP server for ALONE Antigravity Bridge (`alone-bridge-mcp`)."""

import json
import os
import sys
from pathlib import Path
from typing import Any, Dict

BRIDGE_ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(BRIDGE_ROOT))

from src.core.bridge_core import AloneAntigravityBridgeCore  # noqa: E402
from src.events.event_manager import ExecutionEvent  # noqa: E402
from src.tasks.task_manager import TaskLifecycleState  # noqa: E402

TOOLS = [
    {"name": "alone_get_task", "description": "Fetch an ALONE task by task_id.", "inputSchema": {"type": "object", "properties": {"task_id": {"type": "string"}}, "required": ["task_id"]}},
    {"name": "alone_get_project_context", "description": "Fetch ALONE Bridge diagnostics and environment context.", "inputSchema": {"type": "object", "properties": {}}},
    {"name": "alone_get_repository_context", "description": "Fetch authorized GitHub repository context without exposing credentials.", "inputSchema": {"type": "object", "properties": {"task_id": {"type": "string"}}, "required": ["task_id"]}},
    {"name": "alone_get_conversation_history", "description": "Fetch linked ALONE/Antigravity conversation history.", "inputSchema": {"type": "object", "properties": {"alone_conversation_id": {"type": "string"}}, "required": ["alone_conversation_id"]}},
    {"name": "alone_update_task_status", "description": "Update task lifecycle state.", "inputSchema": {"type": "object", "properties": {"task_id": {"type": "string"}, "status": {"type": "string"}}, "required": ["task_id", "status"]}},
    {"name": "alone_publish_agent_event", "description": "Publish an execution event to ALONE.", "inputSchema": {"type": "object", "properties": {"task_id": {"type": "string"}, "event_type": {"type": "string"}, "message": {"type": "string"}}, "required": ["task_id", "event_type", "message"]}},
    {"name": "alone_submit_execution_result", "description": "Submit final verified execution result.", "inputSchema": {"type": "object", "properties": {"task_id": {"type": "string"}, "summary": {"type": "string"}}, "required": ["task_id", "summary"]}},
    {"name": "alone_request_user_approval", "description": "Request explicit Yes/No approval from ALONE user for HIGH/CRITICAL operations.", "inputSchema": {"type": "object", "properties": {"task_id": {"type": "string"}, "description": {"type": "string"}}, "required": ["task_id", "description"]}},
]


class AloneBridgeMCPServer:
    def __init__(self) -> None:
        allowed = [r.strip() for r in os.getenv("ALONE_ALLOWED_REPOS", "").split(",") if r.strip()]
        self.core = AloneAntigravityBridgeCore(allowed_repositories=allowed)
        self.core.connection.diagnostics.mcp_connected = True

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
            return self.core.diagnostics_report()
        if name == "alone_get_task":
            t = self.core.tasks.get_task(args["task_id"])
            return {"task_id": t.task_id, "state": t.state.value, "repository": t.repository_name, "branch": t.branch_name} if t else {"error": "not_found"}
        if name == "alone_get_repository_context":
            t = self.core.tasks.get_task(args["task_id"])
            return {"repository": t.repository_name, "branch": t.branch_name} if t else {"error": "not_found"}
        if name == "alone_get_conversation_history":
            msgs = self.core.conversations.get_alone_history(args["alone_conversation_id"])
            return {"messages": [{"role": m.role, "content": m.content, "task_id": m.task_id} for m in msgs]}
        if name == "alone_update_task_status":
            t = self.core.tasks.transition(args["task_id"], TaskLifecycleState(args["status"]))
            return {"task_id": t.task_id, "state": t.state.value}
        if name == "alone_publish_agent_event":
            ev = ExecutionEvent(event_id=f"ev_{args['task_id']}_{len(self.core.events.list_events(args['task_id']))+1}", task_id=args["task_id"], sequence_number=len(self.core.events.list_events(args["task_id"]))+1, event_type=args["event_type"], message=args["message"])
            return {"published": self.core.publish_event(ev)}
        if name == "alone_request_user_approval":
            t = self.core.tasks.transition(args["task_id"], TaskLifecycleState.WAITING_FOR_APPROVAL)
            return {"task_id": t.task_id, "state": t.state.value}
        if name == "alone_submit_execution_result":
            t = self.core.tasks.transition(args["task_id"], TaskLifecycleState.COMPLETED)
            return {"task_id": t.task_id, "state": t.state.value, "summary": args["summary"]}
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
