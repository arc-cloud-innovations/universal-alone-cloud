from enum import Enum
from typing import List, Dict, Any, Optional
from pydantic import BaseModel, Field


class InstallationLifecycleState(str, Enum):
    NOT_INSTALLED = "NOT_INSTALLED"
    AUTHORIZATION_PENDING = "AUTHORIZATION_PENDING"
    INSTALLATION_PENDING = "INSTALLATION_PENDING"
    VERIFYING = "VERIFYING"
    ACTIVE = "ACTIVE"
    PARTIALLY_AUTHORIZED = "PARTIALLY_AUTHORIZED"
    ORGANIZATION_APPROVAL_PENDING = "ORGANIZATION_APPROVAL_PENDING"
    SUSPENDED = "SUSPENDED"
    REVOKED = "REVOKED"
    UNINSTALLED = "UNINSTALLED"
    VERIFICATION_FAILED = "VERIFICATION_FAILED"
    ERROR = "ERROR"


class AuthorizationStartRequest(BaseModel):
    expected_github_id: Optional[int] = None
    expected_login: Optional[str] = None
    redirect_uri: Optional[str] = "alone://auth/callback"


class AuthorizationStartResponse(BaseModel):
    success: bool
    install_url: str
    state: str
    app_slug: str
    expires_in_seconds: int = 600


class InstallationAccount(BaseModel):
    id: int
    login: str
    type: str = "User"  # "User" or "Organization"
    avatar_url: Optional[str] = None
    html_url: Optional[str] = None


class RepositoryItem(BaseModel):
    id: int
    name: str
    full_name: str
    private: bool = False
    default_branch: str = "main"
    html_url: Optional[str] = None
    permissions: Dict[str, Any] = Field(default_factory=dict)


class InstallationRecord(BaseModel):
    id: Optional[str] = None
    installation_id: int
    user_id: str
    account_id: int
    account_login: str
    account_type: str = "User"
    repository_selection: str = "selected"  # "all" or "selected"
    repository_count: int = 0
    repositories: List[RepositoryItem] = Field(default_factory=list)
    permissions: Dict[str, str] = Field(default_factory=dict)
    status: str = InstallationLifecycleState.ACTIVE.value
    installed_at: Optional[str] = None
    last_verified_at: Optional[str] = None


class GitHubUserProfileModel(BaseModel):
    uid: str
    email: Optional[str] = None
    full_name: Optional[str] = None
    avatar_url: Optional[str] = None
    github_username: Optional[str] = None
    github_user_id: Optional[int] = None
    oauth_status: str = "AUTHENTICATED"


class AuthorizationStatusResponse(BaseModel):
    is_authenticated: bool
    user_id: Optional[str] = None
    github_account: Optional[str] = None
    has_installation: bool
    installations: List[InstallationRecord] = Field(default_factory=list)
    total_repositories: int = 0
    user_profile: Optional[GitHubUserProfileModel] = None


class VerificationResultResponse(BaseModel):
    success: bool
    installation_id: int
    status: str
    account_login: str
    account_type: str
    repository_selection: str
    repository_count: int
    last_verified_at: str
    repositories: List[RepositoryItem] = Field(default_factory=list)
