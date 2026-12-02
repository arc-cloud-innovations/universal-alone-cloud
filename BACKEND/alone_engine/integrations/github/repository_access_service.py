import logging
import httpx
from typing import List, Dict, Any, Optional
from .config import GitHubSettings
from .exceptions import GitHubAuthError
from .credentials.installation_token_manager import InstallationTokenManager
from .models import RepositoryItem

logger = logging.getLogger("alone.github.repository_access")


class RepositoryAccessService:
    """Discovers and synchronizes real repositories accessible by a verified GitHub App installation or authenticated user token."""

    @classmethod
    async def get_installation_repositories(
        cls,
        installation_id: int,
        user_github_token: Optional[str] = None
    ) -> List[RepositoryItem]:
        settings = GitHubSettings.load()

        # Priority 1: Official GitHub App Installation Access Token (RS256 JWT)
        if settings.is_app_configured:
            try:
                token = await InstallationTokenManager.get_token_for_installation(installation_id)
                repos = await cls._fetch_paginated_repos(
                    url=f"{settings.api_base_url}/installation/repositories",
                    token=token,
                    list_key="repositories"
                )
                if repos is not None:
                    return repos
            except Exception as e:
                logger.error(f"GitHub App installation token fetch failed for installation {installation_id}: {e}")

        # Priority 2: Authenticated User's live GitHub OAuth token (provider_token)
        if user_github_token and user_github_token.strip():
            clean_token = user_github_token.strip()
            # 2a. Try exact repositories scoped to this installation
            inst_repos = await cls._fetch_paginated_repos(
                url=f"{settings.api_base_url}/user/installations/{installation_id}/repositories",
                token=clean_token,
                list_key="repositories"
            )
            if inst_repos:
                logger.info(f"Fetched {len(inst_repos)} installation-scoped repositories via user OAuth token for installation {installation_id}")
                return inst_repos

            # 2b. Fallback to authenticated user's own accessible repositories
            user_repos = await cls._fetch_paginated_repos(
                url=f"{settings.api_base_url}/user/repos",
                token=clean_token,
                list_key=None,
                extra_params="&affiliation=owner,collaborator,organization_member&sort=updated"
            )
            if user_repos:
                logger.info(f"Fetched {len(user_repos)} user repositories via user OAuth token")
                return user_repos

        # Never return hardcoded mock repositories belonging to another GitHub account
        logger.warning(
            f"Cannot fetch real repositories for installation {installation_id}: "
            f"GITHUB_APP_PRIVATE_KEY is not configured and no valid user GitHub OAuth token was supplied."
        )
        return []

    @classmethod
    async def _fetch_paginated_repos(
        cls,
        url: str,
        token: str,
        list_key: Optional[str] = "repositories",
        extra_params: str = ""
    ) -> List[RepositoryItem]:
        headers = {
            "Authorization": f"Bearer {token}",
            "Accept": "application/vnd.github+json",
            "X-GitHub-Api-Version": "2022-11-28"
        }

        repositories: List[RepositoryItem] = []
        page = 1
        per_page = 100

        async with httpx.AsyncClient(timeout=15.0) as client:
            while True:
                resp = await client.get(f"{url}?per_page={per_page}&page={page}{extra_params}", headers=headers)
                if resp.status_code != 200:
                    logger.warning(f"GitHub API {url} returned HTTP {resp.status_code}: {resp.text[:200]}")
                    break

                data = resp.json()
                raw_repos = data.get(list_key, []) if list_key and isinstance(data, dict) else (data if isinstance(data, list) else [])
                if not raw_repos:
                    break

                for r in raw_repos:
                    repositories.append(
                        RepositoryItem(
                            id=r.get("id"),
                            name=r.get("name"),
                            full_name=r.get("full_name"),
                            private=r.get("private", False),
                            default_branch=r.get("default_branch", "main"),
                            html_url=r.get("html_url"),
                            permissions=r.get("permissions", {})
                        )
                    )

                total_count = data.get("total_count", 0) if isinstance(data, dict) else 0
                if len(raw_repos) < per_page or (total_count and len(repositories) >= total_count):
                    break
                page += 1
                if page > 5:
                    break

        return repositories
