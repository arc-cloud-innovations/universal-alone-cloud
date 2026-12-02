import time
import httpx
from typing import Dict, Tuple
from ..config import GitHubSettings
from ..exceptions import GitHubAuthError
from .app_jwt_manager import AppJWTManager


class InstallationTokenManager:
    """Fetches and caches short-lived GitHub App Installation Access Tokens."""
    _cache: Dict[int, Tuple[str, float]] = {}  # installation_id -> (token, expires_at)

    @classmethod
    async def get_token_for_installation(cls, installation_id: int) -> str:
        cached = cls._cache.get(installation_id)
        if cached:
            token, expires_at = cached
            if time.time() < (expires_at - 120):  # 2 min safety window
                return token

        jwt_token = AppJWTManager.generate_jwt()
        settings = GitHubSettings.load()
        url = f"{settings.api_base_url}/app/installations/{installation_id}/access_tokens"
        headers = {
            "Authorization": f"Bearer {jwt_token}",
            "Accept": "application/vnd.github+json",
            "X-GitHub-Api-Version": "2022-11-28"
        }

        async with httpx.AsyncClient(timeout=10.0) as client:
            resp = await client.post(url, headers=headers)
            if resp.status_code != 201:
                raise GitHubAuthError(f"GitHub App token creation failed (HTTP {resp.status_code}): {resp.text}")
            data = resp.json()
            token = data["token"]
            expires_at = time.time() + 3500
            cls._cache[installation_id] = (token, expires_at)
            return token
