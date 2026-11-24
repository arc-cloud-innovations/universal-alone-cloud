import time
import jwt
from ..config import GitHubSettings
from ..exceptions import GitHubAuthError


class AppJWTManager:
    """Generates short-lived GitHub App RS256 JWTs (RFC 7519)."""

    @classmethod
    def generate_jwt(cls) -> str:
        settings = GitHubSettings.load()
        if not settings.is_app_configured:
            raise GitHubAuthError("GitHub App credentials (APP_ID and PRIVATE_KEY) are not configured.")

        now = int(time.time())
        payload = {
            "iat": now - 60,
            "exp": now + (9 * 60),  # 9 mins valid (GitHub max is 10 mins)
            "iss": settings.app_id
        }

        pem_key = settings.app_private_key
        if "\\n" in pem_key:
            pem_key = pem_key.replace("\\n", "\n")

        try:
            return jwt.encode(payload, pem_key, algorithm="RS256")
        except Exception as e:
            raise GitHubAuthError(f"Failed to generate GitHub App JWT: {e!s}")
