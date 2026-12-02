"""Extension Core orchestrating all 11 ALONE Antigravity Bridge components."""

from typing import Any, Dict, List, Optional

from src.authentication.auth_manager import AuthenticationManager
from src.communication.acp_executor import AntigravityExecutor
from src.connection.connection_manager import AloneConnectionManager
from src.conversations.conversation_sync import ConversationSyncManager
from src.diagnostics.logger import ConnectionStatus, get_safe_logger
from src.events.event_manager import ExecutionEvent, ExecutionEventManager
from src.repositories.repo_context_manager import RepositoryContextManager
from src.security.permission_manager import SecurityPermissionManager
from src.sessions.session_manager import AgentSessionManager
from src.tasks.task_manager import BridgeTask, TaskCommunicationManager, TaskLifecycleState

logger = get_safe_logger("alone.bridge.core")


class AloneAntigravityBridgeCore:
    """Main orchestrator for ALONE <-> Antigravity communication."""

    def __init__(
        self,
        env_name: Optional[str] = None,
        allowed_repositories: Optional[List[str]] = None,
        shared_secret: str = "",
    ) -> None:
        self.auth = AuthenticationManager("bridge_antigravity_host", shared_secret=shared_secret)
        self.connection = AloneConnectionManager(env_name=env_name, auth_manager=self.auth)
        self.tasks = TaskCommunicationManager()
        self.sessions = AgentSessionManager()
        self.conversations = ConversationSyncManager()
        self.events = ExecutionEventManager()
        self.repos = RepositoryContextManager(allowed_repositories or [])
        self.security = SecurityPermissionManager()
        self.executor = AntigravityExecutor()
        self.connection.diagnostics.antigravity_version = self.executor.get_cli_version()

    def receive_task(self, task: BridgeTask) -> BridgeTask:
        submitted = self.tasks.submit_task(task)
        if len(submitted.history) > 1:
            return submitted  # idempotent duplicate

        self.tasks.transition(submitted.task_id, TaskLifecycleState.AUTHENTICATING)
        self.tasks.transition(submitted.task_id, TaskLifecycleState.VALIDATING_PROJECT)
        self.tasks.transition(submitted.task_id, TaskLifecycleState.RESOLVING_REPOSITORY)
        self.repos.resolve_context(
            requested_repo=submitted.repository_name,
            branch_name=submitted.branch_name,
            github_account_id=submitted.github_account_id or "",
            repository_id=submitted.repository_id or "",
        )
        session = self.sessions.create_or_resume(
            user_id=submitted.user_id,
            alone_conversation_id=submitted.alone_conversation_id,
            repository_name=submitted.repository_name,
            session_id=submitted.antigravity_session_id,
        )
        submitted.antigravity_session_id = session.session_id
        self.connection.diagnostics.active_session_id = session.session_id

        agy_conv = self.conversations.get_linked_antigravity_conv(submitted.alone_conversation_id)
        self.conversations.record_alone_message(
            submitted.alone_conversation_id, "user", submitted.description, submitted.task_id, f"alone:{submitted.task_id}"
        )
        self.conversations.record_antigravity_message(
            agy_conv, "user", submitted.description, submitted.task_id, f"agy:{submitted.task_id}"
        )

        tier, requires_approval = self.security.classify_operation(submitted.description)
        submitted.required_permissions = [tier.value]
        self.tasks.transition(submitted.task_id, TaskLifecycleState.CREATING_TASK)
        self.tasks.transition(submitted.task_id, TaskLifecycleState.QUEUED)
        if requires_approval:
            self.tasks.transition(submitted.task_id, TaskLifecycleState.WAITING_FOR_APPROVAL)
        else:
            self.tasks.transition(submitted.task_id, TaskLifecycleState.DISPATCHING)
        return submitted

    def approve_task(self, task_id: str, actor_user_id: str, approved: bool) -> BridgeTask:
        task = self.tasks.get_task(task_id)
        if not task:
            raise KeyError(f"Unknown task: {task_id}")
        if not self.auth.verify_task_ownership(task.user_id, actor_user_id):
            raise PermissionError("Cross-user approval denied.")
        if approved:
            return self.tasks.transition(task_id, TaskLifecycleState.DISPATCHING)
        return self.tasks.transition(task_id, TaskLifecycleState.CANCELLED)

    def publish_event(self, event: ExecutionEvent) -> bool:
        return self.events.publish(event)

    def diagnostics_report(self) -> Dict[str, Any]:
        d = self.connection.diagnostics
        return {
            "extension_version": d.extension_version,
            "antigravity_version": d.antigravity_version,
            "connection_status": d.connection_status.value,
            "auth_status": d.auth_status,
            "mcp_connected": d.mcp_connected,
            "active_session_id": d.active_session_id,
            "last_sync_ms": d.last_sync_ms,
            "recent_errors": d.recent_errors,
        }
