"""GitHub Lifecycle Store compatibility layer."""

from typing import Any, Dict, List, Optional


class GitHubLifecycleStore:
    @staticmethod
    def get_user_connections(user_id: str) -> List[Dict[str, Any]]:
        return []

    @staticmethod
    def get_connection_repositories(installation_id: int) -> List[Dict[str, Any]]:
        return []
