"""ALONE Integrations — Antigravity Cloud Connection, Workspace & Session Coordinator."""

from datetime import datetime, timezone
from typing import Any, Dict, List, Optional
from cloud.supabase_client import SupabaseServiceClient


VALID_CONNECTION_STATES = {
    "DISCONNECTED",
    "CONNECTING",
    "AUTHENTICATING",
    "CONNECTED",
    "IDLE",
    "BUSY",
    "RECONNECTING",
    "ERROR",
    "REVOKED",
    "ONLINE",
    "OFFLINE",
}


class AntigravityCloudCoordinator:
    """Manages agent_connections, agent_workspaces, agent_sessions, and recovery state."""

    def __init__(self, db: SupabaseServiceClient):
        self.db = db

    async def set_connection_state(self, connection_id: str, state: str, error_message: Optional[str] = None) -> None:
        normalized = (state or "DISCONNECTED").upper()
        if normalized not in VALID_CONNECTION_STATES:
            raise ValueError(f"Unsupported connection state: {normalized}")
        now_iso = datetime.now(timezone.utc).isoformat()
        patch: Dict[str, Any] = {"connection_status": normalized, "last_heartbeat_at": now_iso}
        if normalized in ("DISCONNECTED", "REVOKED"):
            patch["disconnected_at"] = now_iso
        if error_message:
            patch["metadata"] = {"last_error": error_message[:500]}
        await self.db.update("agent_connections", f"connection_id=eq.{connection_id}", patch)

    async def register_connection(
        self,
        *,
        connection_id: str,
        user_id: str,
        device_id: str,
        worker_id: str,
        capabilities: List[str],
        workspaces: List[Dict[str, Any]],
        metadata: Optional[Dict[str, Any]] = None,
    ) -> Dict[str, Any]:
        now_iso = datetime.now(timezone.utc).isoformat()
        conn_row = {
            "connection_id": connection_id,
            "user_id": user_id,
            "device_id": device_id,
            "worker_id": worker_id,
            "connection_status": "ONLINE",
            "last_heartbeat_at": now_iso,
            "supported_capabilities": capabilities,
            "connected_at": now_iso,
            "disconnected_at": None,
            "metadata": metadata or {},
        }
        await self.db.insert("agent_connections", conn_row, upsert=True)

        # Mirror to legacy automation_workers for UI backward compatibility
        try:
            await self.db.insert(
                "automation_workers",
                {
                    "worker_id": worker_id,
                    "user_id": user_id,
                    "host_name": (metadata or {}).get("host_name", "macOS (Apple Silicon / Darwin)"),
                    "os_platform": (metadata or {}).get("os_platform", "Darwin arm64"),
                    "agy_cli_version": (metadata or {}).get("agy_cli_version", "1.5.16"),
                    "active_workspace": workspaces[0]["root_path"] if workspaces else "/Users/revengecompany/AndroidStudioProjects/ARC CLOUD/ALONE",
                    "status": "ONLINE",
                    "last_heartbeat": now_iso,
                    "metadata": metadata or {},
                },
                upsert=True,
            )
        except Exception:
            pass

        for ws in workspaces:
            await self.db.insert(
                "agent_workspaces",
                {
                    "workspace_id": ws["workspace_id"],
                    "user_id": user_id,
                    "connection_id": connection_id,
                    "name": ws.get("name", ws["workspace_id"]),
                    "root_path": ws["root_path"],
                    "repository_url": ws.get("repository_url"),
                    "default_branch": ws.get("default_branch", "main"),
                    "is_authorized": True,
                    "updated_at": now_iso,
                },
                upsert=True,
            )

        return {"connection_id": connection_id, "status": "ONLINE", "workspaces": len(workspaces)}

    async def heartbeat(
        self,
        *,
        connection_id: str,
        worker_id: str,
        status: str = "ONLINE",
        active_task_id: Optional[str] = None,
    ) -> Dict[str, Any]:
        now_iso = datetime.now(timezone.utc).isoformat()
        await self.db.update(
            "agent_connections",
            f"connection_id=eq.{connection_id}",
            {"connection_status": status, "last_heartbeat_at": now_iso},
        )
        try:
            await self.db.update(
                "automation_workers",
                f"worker_id=eq.{worker_id}",
                {"status": status, "last_heartbeat": now_iso},
            )
        except Exception:
            pass

        # Return any unfinished tasks for this worker so it can reconcile on reconnect
        unfinished = await self.db.select(
            "automation_tasks",
            f"assigned_worker_id=eq.{worker_id}&status=in.(DISPATCHING,DELIVERED,ACCEPTED,RUNNING,WAITING_FOR_APPROVAL)&limit=5",
        )
        return {"status": status, "unfinished_tasks": unfinished, "active_task_id": active_task_id}

    async def upsert_session(
        self,
        *,
        session_id: str,
        user_id: str,
        connection_id: str,
        workspace_id: str,
        antigravity_conversation_id: Optional[str] = None,
        status: str = "ACTIVE",
    ) -> Dict[str, Any]:
        now_iso = datetime.now(timezone.utc).isoformat()
        row = {
            "session_id": session_id,
            "user_id": user_id,
            "connection_id": connection_id,
            "workspace_id": workspace_id,
            "antigravity_conversation_id": antigravity_conversation_id,
            "status": status,
            "last_active_at": now_iso,
        }
        inserted = await self.db.insert("agent_sessions", row, upsert=True)
        return inserted[0] if inserted else row
