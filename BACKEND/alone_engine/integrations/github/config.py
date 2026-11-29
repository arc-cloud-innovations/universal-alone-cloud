import os
from pydantic import BaseModel, Field


class GitHubSettings(BaseModel):
    """Configuration settings for ALONE GitHub App Authorization Engine."""
    client_id: str = Field(default_factory=lambda: os.getenv("GITHUB_APP_CLIENT_ID", os.getenv("GITHUB_CLIENT_ID", "Iv23liIDqlrOMzzauwvs")))
    client_secret: str = Field(default_factory=lambda: os.getenv("GITHUB_APP_CLIENT_SECRET", os.getenv("GITHUB_CLIENT_SECRET", "")))
    app_id: str = Field(default_factory=lambda: os.getenv("GITHUB_APP_ID", "5977225"))
    app_private_key: str = Field(default_factory=lambda: os.getenv("GITHUB_APP_PRIVATE_KEY", ""))
    app_slug: str = Field(default_factory=lambda: os.getenv("GITHUB_APP_SLUG", "alone-cloud-engine"))
    webhook_secret: str = Field(default_factory=lambda: os.getenv("GITHUB_WEBHOOK_SECRET", ""))
    redirect_uri: str = Field(default_factory=lambda: os.getenv("GITHUB_REDIRECT_URI", "alone://auth/callback"))
    api_base_url: str = "https://api.github.com"
    graphql_url: str = "https://api.github.com/graphql"
    token_expiry_margin_seconds: int = 120
    default_task_timeout_seconds: int = 900
    max_concurrent_workers: int = 8

    # Supabase credentials
    supabase_url: str = Field(default_factory=lambda: os.getenv("SUPABASE_URL", "https://rikhxcqwtnljurvrulyv.supabase.co"))
    supabase_service_role_key: str = Field(default_factory=lambda: os.getenv("SUPABASE_SERVICE_ROLE_KEY", os.getenv("SUPABASE_KEY", "")))
    supabase_anon_key: str = Field(default_factory=lambda: os.getenv("SUPABASE_ANON_KEY", "sb_publishable_sGfli4SsYMGo7CdbSe74kg_wP18647Z"))

    @classmethod
    def load(cls) -> "GitHubSettings":
        return cls()

    @property
    def is_oauth_configured(self) -> bool:
        return bool(self.client_id and self.client_secret)

    @property
    def is_app_configured(self) -> bool:
        return bool(self.app_id and self.app_private_key)
