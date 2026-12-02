"""Authorized GitHub Repository Context Manager (no duplicate auth, no token leaks)."""

from dataclasses import dataclass, field
from typing import Dict, List

from src.security.permission_manager import SecurityPermissionManager


@dataclass
class RepositoryContext:
    github_account_id: str
    repository_id: str
    repository_name: str
    branch_name: str
    relevant_files: List[str] = field(default_factory=list)
    last_commit_sha: str = ""


class RepositoryContextManager:
    """Provides strictly scoped, authorized repository metadata without exposing credentials."""

    def __init__(self, allowed_repositories: List[str]) -> None:
        self._allowed = list(allowed_repositories)

    def resolve_context(
        self,
        requested_repo: str,
        branch_name: str,
        github_account_id: str,
        repository_id: str = "",
        relevant_files: List[str] | None = None,
    ) -> RepositoryContext:
        if not SecurityPermissionManager.authorize_repository(requested_repo, self._allowed):
            raise PermissionError(f"Repository '{requested_repo}' is not authorized for this user/task.")
        return RepositoryContext(
            github_account_id=github_account_id,
            repository_id=repository_id or requested_repo,
            repository_name=requested_repo,
            branch_name=branch_name or "main",
            relevant_files=list(relevant_files or []),
        )

    @staticmethod
    def sanitize_context_payload(raw: Dict[str, object]) -> Dict[str, object]:
        blocked = {"access_token", "refresh_token", "private_key", "service_role_key", "gh_token"}
        return {k: v for k, v in raw.items() if k.lower() not in blocked}
