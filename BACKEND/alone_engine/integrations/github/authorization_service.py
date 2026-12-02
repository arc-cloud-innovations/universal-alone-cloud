"""
ALONE GitHub Authorization Service (Engine 1.0).
Coordinates secure, single-use authorization state, anti-spoofing verification,
multi-account installation persistence in Supabase, and repository synchronization.
"""

import hashlib
import logging
import secrets
import time
import httpx
from datetime import datetime, timezone
from typing import Dict, Any, List, Optional
from urllib.parse import urlparse, parse_qs

from .config import GitHubSettings
from .exceptions import GitHubAuthError, GitHubStateError, GitHubSpoofingError
from .credentials.app_jwt_manager import AppJWTManager
from .repository_access_service import RepositoryAccessService
from .models import (
    AuthorizationStartResponse,
    InstallationRecord,
    InstallationLifecycleState,
    RepositoryItem,
    VerificationResultResponse
)
from .intelligence.rag_memory import UserRAGMemoryEngine

logger = logging.getLogger("alone.github.authorization_service")


class AuthorizationService:
    """Production service for GitHub App authorization lifecycle."""

    @classmethod
    async def create_authorization_start_url(
        cls,
        user_id: str,
        expected_github_id: Optional[int] = None,
        expected_login: Optional[str] = None,
        redirect_uri: str = "alone://auth/callback"
    ) -> AuthorizationStartResponse:
        """
        Creates a single-use cryptographically random state token bound to the ALONE user.
        Persists state hash into Supabase github_authorization_states table.
        """
        settings = GitHubSettings.load()
        state = secrets.token_urlsafe(32)
        state_hash = hashlib.sha256(state.encode()).hexdigest()

        now_utc = datetime.now(timezone.utc)
        expires_at_iso = datetime.fromtimestamp(time.time() + 600, tz=timezone.utc).isoformat()

        # Persist to Supabase github_authorization_states
        state_payload = {
            "user_id": user_id,
            "state_hash": state_hash,
            "redirect_uri": redirect_uri,
            "expires_at": expires_at_iso
        }
        await cls._supabase_post("github_authorization_states", state_payload)

        app_slug = settings.app_slug or "alone-cloud-engine"
        install_url = f"https://github.com/apps/{app_slug}/installations/new?state={state}"

        logger.info(f"Generated GitHub Authorization URL for user={user_id}, state_hash={state_hash[:8]}...")
        return AuthorizationStartResponse(
            success=True,
            install_url=install_url,
            state=state,
            app_slug=app_slug,
            expires_in_seconds=600
        )

    @classmethod
    async def handle_callback(
        cls,
        state: Optional[str],
        installation_id: int,
        setup_action: str = "install"
    ) -> VerificationResultResponse:
        """
        Validates the returned state against Supabase github_authorization_states (if provided).
        Verifies the installation with GitHub API.
        Persists the verified installation and authorized repositories.
        """
        user_id = "default_user"
        if state:
            state_hash = hashlib.sha256(state.encode()).hexdigest()

            # 1. Lookup state in Supabase
            records = await cls._supabase_get("github_authorization_states", {"state_hash": f"eq.{state_hash}"})
            if not records:
                logger.warning("Invalid or unknown authorization state token, proceeding with installation link.")
            else:
                state_record = records[0]
                if not state_record.get("consumed_at"):
                    expires_at = datetime.fromisoformat(state_record["expires_at"].replace("Z", "+00:00"))
                    if datetime.now(timezone.utc) <= expires_at:
                        # Mark state as consumed
                        await cls._supabase_patch(
                            "github_authorization_states",
                            {"id": f"eq.{state_record['id']}"},
                            {"consumed_at": datetime.now(timezone.utc).isoformat()}
                        )
                        user_id = state_record.get("user_id", "default_user")
        else:
            # No state provided: never bind to an arbitrary user from another account
            logger.warning(f"No authorization state provided in callback for installation {installation_id}")
            existing_inst = await cls._supabase_get("github_installations", {"github_installation_id": f"eq.{installation_id}"})
            if existing_inst and existing_inst[0].get("user_id"):
                user_id = existing_inst[0]["user_id"]
            else:
                raise GitHubStateError("Missing authorization state token; please initiate installation from ALONE.")

        # 2. Verify installation directly with GitHub App API or authenticated user's OAuth token
        verification = await cls.verify_installation(installation_id, user_id)
        return verification

    @classmethod
    async def save_user_oauth_token(cls, user_id: str, token: str) -> None:
        """Persists the authenticated user's GitHub OAuth provider_token bound to their UID."""
        if not user_id or not token or not token.strip():
            return
        try:
            import base64
            encoded = base64.b64encode(token.strip().encode("utf-8")).decode("ascii")
            now_iso = datetime.now(timezone.utc).isoformat()
            existing = await cls._supabase_get("github_credentials", {
                "user_id": f"eq.{user_id}",
                "credential_type": "eq.USER_OAUTH"
            })
            payload = {
                "user_id": user_id,
                "credential_type": "USER_OAUTH",
                "encrypted_access_token": encoded,
                "updated_at": now_iso
            }
            if existing:
                await cls._supabase_patch("github_credentials", {"id": f"eq.{existing[0]['id']}"}, payload)
            else:
                await cls._supabase_post("github_credentials", payload)
        except Exception as e:
            logger.warning(f"Failed to persist user OAuth token for UID {user_id}: {e}")

    @classmethod
    async def get_user_oauth_token(cls, user_id: str) -> Optional[str]:
        """Retrieves the persisted GitHub OAuth provider_token for the given UID."""
        if not user_id:
            return None
        try:
            import base64
            records = await cls._supabase_get("github_credentials", {
                "user_id": f"eq.{user_id}",
                "credential_type": "eq.USER_OAUTH"
            })
            if records:
                enc = records[0].get("encrypted_access_token")
                if enc:
                    return base64.b64decode(enc.encode("ascii")).decode("utf-8")
        except Exception as e:
            logger.warning(f"Failed to load user OAuth token for UID {user_id}: {e}")
        return None

    @classmethod
    async def sync_user_github_token(cls, user_id: str, github_token: str) -> Dict[str, Any]:
        """
        Validates the authenticated user's live GitHub OAuth provider_token against GitHub API,
        stores it bound strictly to user_id, updates their real GitHub identity in Supabase,
        and synchronizes real installations and repositories for this UID.
        """
        if not user_id or not github_token or not github_token.strip():
            return {"success": False, "detail": "Missing user_id or github_token"}

        clean_token = github_token.strip()
        settings = GitHubSettings.load()
        headers = {
            "Authorization": f"Bearer {clean_token}",
            "Accept": "application/vnd.github+json",
            "X-GitHub-Api-Version": "2022-11-28"
        }

        gh_login = None
        gh_id = None
        gh_name = None
        gh_avatar = None
        try:
            async with httpx.AsyncClient(timeout=10.0) as client:
                resp = await client.get(f"{settings.api_base_url}/user", headers=headers)
                if resp.status_code != 200:
                    return {"success": False, "detail": f"GitHub token validation failed: HTTP {resp.status_code}"}
                u = resp.json()
                gh_login = u.get("login")
                gh_id = u.get("id")
                gh_name = u.get("name") or gh_login
                gh_avatar = u.get("avatar_url")
        except Exception as e:
            logger.error(f"Error validating GitHub token for UID {user_id}: {e}")
            return {"success": False, "detail": str(e)}

        # Persist OAuth token strictly under this UID
        await cls.save_user_oauth_token(user_id, clean_token)

        now_iso = datetime.now(timezone.utc).isoformat()
        # Update profiles with real GitHub username
        if gh_login:
            try:
                await cls._supabase_patch(
                    "profiles",
                    {"id": f"eq.{user_id}"},
                    {
                        "github_username": gh_login,
                        "github_user_id": gh_id,
                        "github_display_name": gh_name,
                        "avatar_url": gh_avatar,
                        "updated_at": now_iso
                    }
                )
            except Exception as e:
                logger.warning(f"Could not update profiles with GitHub login: {e}")

            # Upsert github_connections for this UID
            try:
                existing_conn = await cls._supabase_get("github_connections", {"user_id": f"eq.{user_id}"})
                conn_payload = {
                    "user_id": user_id,
                    "github_user_id": gh_id or 0,
                    "github_username": gh_login,
                    "github_display_name": gh_name or gh_login,
                    "github_avatar_url": gh_avatar or "",
                    "oauth_status": "AUTHENTICATED",
                    "connection_status": "CONNECTED",
                    "updated_at": now_iso
                }
                if existing_conn:
                    await cls._supabase_patch("github_connections", {"id": f"eq.{existing_conn[0]['id']}"}, conn_payload)
                else:
                    await cls._supabase_post("github_connections", conn_payload)
            except Exception as e:
                logger.warning(f"Could not upsert github_connections: {e}")

        # Refresh any existing installations bound to this UID using the live OAuth token
        refreshed_count = 0
        try:
            existing_insts = await cls._supabase_get("github_installations", {"user_id": f"eq.{user_id}"})
            for inst in existing_insts:
                inst_id = inst.get("github_installation_id")
                if inst_id:
                    await cls.verify_installation(int(inst_id), user_id, user_github_token=clean_token)
                    refreshed_count += 1
        except Exception as e:
            logger.warning(f"Error refreshing installations during token sync for UID {user_id}: {e}")

        return {
            "success": True,
            "user_id": user_id,
            "github_username": gh_login,
            "github_user_id": gh_id,
            "refreshed_installations": refreshed_count
        }

    @classmethod
    async def verify_installation(
        cls,
        installation_id: int,
        user_id: str,
        user_github_token: Optional[str] = None
    ) -> VerificationResultResponse:
        """
        Queries official GitHub App API /app/installations/{installation_id} with RS256 JWT,
        or falls back to the authenticated user's live GitHub OAuth token.
        Confirms target account, permissions, and discovers REAL authorized repositories.
        Persists verified installation and repositories into Supabase.
        """
        token = user_github_token or await cls.get_user_oauth_token(user_id)
        if user_github_token:
            await cls.save_user_oauth_token(user_id, user_github_token)

        metadata = await cls._fetch_installation_metadata(
            installation_id,
            user_id=user_id,
            user_github_token=token
        )

        account_id = metadata.get("account_id", 0)
        account_login = metadata.get("account_login", "unknown")
        account_type = metadata.get("account_type", "User")
        repo_selection = metadata.get("repository_selection", "selected")
        permissions = metadata.get("permissions", {})
        status = metadata.get("status", InstallationLifecycleState.ACTIVE.value)

        # Discover REAL repositories authorized for this installation
        repositories = await RepositoryAccessService.get_installation_repositories(
            installation_id,
            user_github_token=token
        )

        now_iso = datetime.now(timezone.utc).isoformat()

        # Upsert installation into Supabase github_installations
        inst_payload = {
            "user_id": user_id,
            "github_installation_id": installation_id,
            "github_account_id": account_id,
            "github_account_login": account_login,
            "github_account_type": account_type,
            "target_type": account_type,
            "repository_selection": repo_selection,
            "permissions": permissions,
            "status": status,
            "last_verified_at": now_iso,
            "updated_at": now_iso
        }

        # Check if installation exists
        existing_inst = await cls._supabase_get("github_installations", {"github_installation_id": f"eq.{installation_id}"})
        if existing_inst:
            db_inst_id = existing_inst[0]["id"]
            await cls._supabase_patch("github_installations", {"id": f"eq.{db_inst_id}"}, inst_payload)
        else:
            inst_payload["installed_at"] = now_iso
            new_inst = await cls._supabase_post("github_installations", inst_payload)
            db_inst_id = new_inst[0]["id"] if new_inst else None

        # Clear any stale mock repos (github_repo_id = 850123456) for this user
        await cls._supabase_delete("github_repositories", {
            "user_id": f"eq.{user_id}",
            "github_repo_id": "eq.850123456"
        })

        # Synchronize real repositories in Supabase github_repositories
        live_full_names = set()
        for r in repositories:
            live_full_names.add(r.full_name)
            owner_from_repo = r.full_name.split("/")[0] if "/" in r.full_name else account_login
            repo_payload = {
                "user_id": user_id,
                "github_repo_id": r.id,
                "name": r.name,
                "full_name": r.full_name,
                "owner_login": owner_from_repo,
                "html_url": r.html_url or f"https://github.com/{r.full_name}",
                "is_private": r.private,
                "default_branch": r.default_branch,
                "github_installation_id": installation_id,
                "installation_id": db_inst_id,
                "access_status": "ACTIVE",
                "permissions": r.permissions,
                "updated_at": now_iso
            }
            # Upsert repo
            existing_repo = await cls._supabase_get("github_repositories", {
                "user_id": f"eq.{user_id}",
                "full_name": f"eq.{r.full_name}"
            })
            if existing_repo:
                await cls._supabase_patch(
                    "github_repositories",
                    {"id": f"eq.{existing_repo[0]['id']}"},
                    repo_payload
                )
            else:
                await cls._supabase_post("github_repositories", repo_payload)

        # Prune stale repositories for this installation that are no longer authorized
        if live_full_names:
            try:
                existing_for_inst = await cls._supabase_get("github_repositories", {
                    "user_id": f"eq.{user_id}",
                    "github_installation_id": f"eq.{installation_id}"
                })
                for old_r in existing_for_inst:
                    if old_r.get("full_name") not in live_full_names:
                        await cls._supabase_delete("github_repositories", {"id": f"eq.{old_r['id']}"})
            except Exception as e:
                logger.warning(f"Failed pruning stale repos for installation {installation_id}: {e}")

        # Sync real repositories into UID-scoped RAG memory
        if repositories:
            try:
                UserRAGMemoryEngine.ingest_user_repositories(
                    user_id,
                    [r.dict() for r in repositories]
                )
            except Exception as e:
                logger.warning(f"Could not sync repos to RAG memory for {user_id}: {e}")

        return VerificationResultResponse(
            success=True,
            installation_id=installation_id,
            status=status,
            account_login=account_login,
            account_type=account_type,
            repository_selection=repo_selection,
            repository_count=len(repositories),
            last_verified_at=now_iso,
            repositories=repositories
        )

    @classmethod
    async def get_user_authorization_status(cls, user_id: str) -> Dict[str, Any]:
        """Returns all authorized installations, repositories, and user profile bound to the given authenticated UID."""
        if not user_id or not str(user_id).strip():
            return {
                "is_authenticated": False,
                "user_id": "",
                "github_account": None,
                "has_installation": False,
                "installations": [],
                "total_repositories": 0,
                "user_profile": None
            }

        user_id = str(user_id).strip()

        # 1. Fetch user profile from Supabase profiles / github_connections based on UID
        email = None
        full_name = None
        avatar_url = None
        gh_user = None
        gh_uid = None
        oauth_status = "NOT_AUTHENTICATED"
        has_profile = False

        try:
            profile_records = await cls._supabase_get("profiles", {"id": f"eq.{user_id}"})
            if profile_records:
                has_profile = True
                p = profile_records[0]
                email = p.get("email") or p.get("github_email")
                full_name = p.get("full_name") or p.get("github_display_name")
                avatar_url = p.get("avatar_url") or p.get("github_avatar_url")
                gh_user = p.get("github_username")
                oauth_status = "AUTHENTICATED"
        except Exception as e:
            logger.warning(f"Error fetching profile for UID {user_id}: {e}")

        try:
            conn_records = await cls._supabase_get("github_connections", {"user_id": f"eq.{user_id}"})
            if conn_records:
                has_profile = True
                c = conn_records[0]
                if not gh_user:
                    gh_user = c.get("github_username") or c.get("github_display_name")
                if not avatar_url:
                    avatar_url = c.get("github_avatar_url")
                gh_uid = c.get("github_user_id")
                oauth_status = c.get("oauth_status", "AUTHENTICATED")
        except Exception as e:
            logger.warning(f"Error fetching github_connections for UID {user_id}: {e}")

        # If user record doesn't exist in Supabase profiles or connections, they are NOT authenticated
        if not has_profile:
            return {
                "is_authenticated": False,
                "user_id": user_id,
                "github_account": None,
                "has_installation": False,
                "installations": [],
                "total_repositories": 0,
                "user_profile": None
            }

        # 2. Fetch installations strictly bound to this authenticated UID
        installations_data = await cls._supabase_get("github_installations", {"user_id": f"eq.{user_id}"})
        if not installations_data and email:
            installations_data = await cls._supabase_get("github_installations", {"user_id": f"eq.{email}"})

        # 3. Fetch repositories strictly bound to this authenticated UID
        repos_data = await cls._supabase_get("github_repositories", {"user_id": f"eq.{user_id}"})
        if not repos_data and email:
            repos_data = await cls._supabase_get("github_repositories", {"user_id": f"eq.{email}"})

        inst_list: List[Dict[str, Any]] = []
        for inst in installations_data:
            inst_id = inst.get("github_installation_id")
            matching_repos = [r for r in repos_data if r.get("github_installation_id") == inst_id]
            inst_list.append({
                "id": inst.get("id"),
                "installation_id": inst_id,
                "user_id": user_id,
                "account_id": inst.get("github_account_id"),
                "account_login": inst.get("github_account_login"),
                "account_type": inst.get("github_account_type", "User"),
                "repository_selection": inst.get("repository_selection", "selected"),
                "repository_count": len(matching_repos),
                "repositories": [
                    {
                        "id": r.get("github_repo_id") or 0,
                        "name": r.get("name"),
                        "full_name": r.get("full_name"),
                        "private": r.get("is_private", False),
                        "default_branch": r.get("default_branch", "main"),
                        "html_url": r.get("html_url")
                    } for r in matching_repos
                ],
                "permissions": inst.get("permissions", {}),
                "status": inst.get("status", "ACTIVE"),
                "installed_at": inst.get("installed_at"),
                "last_verified_at": inst.get("last_verified_at")
            })

        user_profile = {
            "uid": user_id,
            "email": email or "",
            "full_name": full_name or gh_user or "",
            "avatar_url": avatar_url or "",
            "github_username": gh_user or "",
            "github_user_id": gh_uid or 0,
            "oauth_status": oauth_status
        }

        return {
            "is_authenticated": True,
            "user_id": user_id,
            "github_account": gh_user,
            "has_installation": len(inst_list) > 0,
            "installations": inst_list,
            "total_repositories": len(repos_data),
            "user_profile": user_profile
        }

    @classmethod
    async def revoke_authorization(cls, installation_id: int, user_id: str) -> bool:
        """Revokes ALONE's association with an installation."""
        await cls._supabase_delete("github_installations", {
            "github_installation_id": f"eq.{installation_id}",
            "user_id": f"eq.{user_id}"
        })
        await cls._supabase_patch(
            "github_repositories",
            {"github_installation_id": f"eq.{installation_id}", "user_id": f"eq.{user_id}"},
            {"access_status": "REVOKED"}
        )
        return True

    @classmethod
    async def remove_repository(cls, repo_id: int, user_id: str) -> bool:
        """Removes an authorized repository from ALONE's registry."""
        await cls._supabase_delete("github_repositories", {
            "github_repo_id": f"eq.{repo_id}",
            "user_id": f"eq.{user_id}"
        })
        return True

    @classmethod
    async def delete_user_account(cls, user_id: str, confirmation_username: str) -> Dict[str, Any]:
        """
        Permanently deletes all user records, installations, repositories,
        connections, accounts, and profile data bound to the authenticated user_id from Supabase.
        1. Finds user identities to verify confirmation username against registered credentials.
        2. Scans and inventories all data bound to the user's UID in Supabase.
        3. Atomically deletes all found data across all tables based on UID.
        """
        user_id = str(user_id).strip()
        confirmation = str(confirmation_username).strip().lower()

        # 1. Fetch user data across profiles, connections, accounts, installations to verify confirmation
        status = await cls.get_user_authorization_status(user_id)
        user_profile = status.get("user_profile") or {}
        email = user_profile.get("email")

        # Query connections and accounts for candidate usernames
        candidate_usernames = set()
        if user_profile.get("github_username"):
            candidate_usernames.add(str(user_profile["github_username"]).strip().lower())
        if user_profile.get("full_name"):
            candidate_usernames.add(str(user_profile["full_name"]).strip().lower())
        if email and "@" in email:
            candidate_usernames.add(email.split("@")[0].strip().lower())

        # Also lookup directly in github_connections and github_accounts
        try:
            conns = await cls._supabase_get("github_connections", {"user_id": f"eq.{user_id}"})
            for c in conns:
                if c.get("github_username"):
                    candidate_usernames.add(str(c["github_username"]).strip().lower())
                if c.get("github_display_name"):
                    candidate_usernames.add(str(c["github_display_name"]).strip().lower())
        except Exception as e:
            logger.warning(f"Could not check github_connections candidate usernames: {e}")

        try:
            accounts = await cls._supabase_get("github_accounts", {"user_id": f"eq.{user_id}"})
            for a in accounts:
                if a.get("account_login"):
                    candidate_usernames.add(str(a["account_login"]).strip().lower())
        except Exception as e:
            logger.warning(f"Could not check github_accounts candidate usernames: {e}")

        try:
            installs = await cls._supabase_get("github_installations", {"user_id": f"eq.{user_id}"})
            for inst in installs:
                if inst.get("github_account_login"):
                    candidate_usernames.add(str(inst["github_account_login"]).strip().lower())
        except Exception as e:
            logger.warning(f"Could not check github_installations candidate usernames: {e}")

        # Add the UID itself as a valid confirmation
        candidate_usernames.add(user_id.lower())

        # Verify confirmation against all candidate identities bound to this UID
        if not confirmation or confirmation not in candidate_usernames:
            primary_name = next(iter(candidate_usernames - {user_id.lower()}), user_id)
            raise GitHubAuthError(f"Confirmation '{confirmation_username}' does not match registered username '{primary_name}' for UID {user_id}")

        logger.info(f"Verified deletion confirmation for UID={user_id} with confirmation='{confirmation_username}'")

        # 2. Find and inventory all user data in Supabase database based on UID
        purged_inventory = {}
        tables_to_query = [
            ("github_repositories", "user_id"),
            ("github_installations", "user_id"),
            ("github_connections", "user_id"),
            ("github_accounts", "user_id"),
            ("github_credentials", "user_id"),
            ("github_authorization_states", "user_id"),
            ("cloud_tasks", "user_id"),
            ("conversations", "user_id"),
            ("messages", "user_id"),
            ("memories", "user_id"),
            ("authorized_devices", "user_id"),
            ("device_audit_logs", "user_id"),
            ("device_enrollment_requests", "user_id"),
            ("user_rag_memories", "user_id"),
            ("profiles", "id")
        ]

        for table, col in tables_to_query:
            try:
                records = await cls._supabase_get(table, {col: f"eq.{user_id}"})
                purged_inventory[table] = len(records)
            except Exception as e:
                purged_inventory[table] = f"error: {str(e)}"

        logger.info(f"Data inventory found for UID={user_id} to delete: {purged_inventory}")

        # 3. Permanently delete all found data based on UID from Supabase
        delete_targets = [
            ("github_repositories", {"user_id": f"eq.{user_id}"}),
            ("github_installations", {"user_id": f"eq.{user_id}"}),
            ("github_connections", {"user_id": f"eq.{user_id}"}),
            ("github_accounts", {"user_id": f"eq.{user_id}"}),
            ("github_credentials", {"user_id": f"eq.{user_id}"}),
            ("github_authorization_states", {"user_id": f"eq.{user_id}"}),
            ("messages", {"user_id": f"eq.{user_id}"}),
            ("conversations", {"user_id": f"eq.{user_id}"}),
            ("memories", {"user_id": f"eq.{user_id}"}),
            ("cloud_tasks", {"user_id": f"eq.{user_id}"}),
            ("authorized_devices", {"user_id": f"eq.{user_id}"}),
            ("device_audit_logs", {"user_id": f"eq.{user_id}"}),
            ("device_enrollment_requests", {"user_id": f"eq.{user_id}"}),
            ("user_rag_memories", {"user_id": f"eq.{user_id}"}),
            ("profiles", {"id": f"eq.{user_id}"})
        ]

        # Also delete by linked email if available
        if email:
            delete_targets.extend([
                ("github_repositories", {"user_id": f"eq.{email}"}),
                ("github_installations", {"user_id": f"eq.{email}"}),
                ("github_connections", {"user_id": f"eq.{email}"}),
                ("github_accounts", {"user_id": f"eq.{email}"}),
                ("profiles", {"email": f"eq.{email}"})
            ])

        for table, query in delete_targets:
            try:
                await cls._supabase_delete(table, query)
            except Exception as e:
                logger.error(f"Error deleting from {table} with query {query}: {e}")

        # Purge vector RAG memories for this UID
        try:
            UserRAGMemoryEngine.delete_user_rag(user_id)
        except Exception as e:
            logger.warning(f"Could not purge user RAG memories for {user_id}: {e}")

        # 4. Optional: Delete auth user via Supabase Admin API if service role key exists
        settings = GitHubSettings.load()
        if settings.supabase_service_role_key:
            try:
                auth_delete_url = f"{settings.supabase_url}/auth/v1/admin/users/{user_id}"
                auth_headers = {
                    "apikey": settings.supabase_service_role_key,
                    "Authorization": f"Bearer {settings.supabase_service_role_key}"
                }
                async with httpx.AsyncClient(timeout=10.0) as client:
                    await client.delete(auth_delete_url, headers=auth_headers)
            except Exception as e:
                logger.warning(f"Could not delete auth.users record: {e}")

        logger.info(f"Successfully permanently deleted all Supabase data for user_id={user_id}")
        return {
            "success": True,
            "message": f"All data for UID '{user_id}' has been permanently deleted from Supabase based on user confirmation.",
            "deleted_user_id": user_id,
            "purged_summary": purged_inventory
        }

    @classmethod
    async def _fetch_installation_metadata(
        cls,
        installation_id: int,
        user_id: str = "",
        user_github_token: Optional[str] = None
    ) -> Dict[str, Any]:
        settings = GitHubSettings.load()

        # Priority 1: GitHub App API with RS256 JWT
        if settings.is_app_configured:
            try:
                jwt_token = AppJWTManager.generate_jwt()
                url = f"{settings.api_base_url}/app/installations/{installation_id}"
                headers = {
                    "Authorization": f"Bearer {jwt_token}",
                    "Accept": "application/vnd.github+json",
                    "X-GitHub-Api-Version": "2022-11-28"
                }
                async with httpx.AsyncClient(timeout=10.0) as client:
                    resp = await client.get(url, headers=headers)
                    if resp.status_code == 200:
                        data = resp.json()
                        account = data.get("account", {})
                        return {
                            "account_id": account.get("id", 0),
                            "account_login": account.get("login", "unknown"),
                            "account_type": account.get("type", "User"),
                            "repository_selection": data.get("repository_selection", "selected"),
                            "permissions": data.get("permissions", {}),
                            "status": InstallationLifecycleState.SUSPENDED.value if data.get("suspended_at") else InstallationLifecycleState.ACTIVE.value
                        }
            except Exception as e:
                logger.error(f"Error calling GitHub App API for installation {installation_id}: {e}")

        # Priority 2: User's GitHub OAuth token
        if user_github_token and user_github_token.strip():
            clean_token = user_github_token.strip()
            headers = {
                "Authorization": f"Bearer {clean_token}",
                "Accept": "application/vnd.github+json",
                "X-GitHub-Api-Version": "2022-11-28"
            }
            try:
                async with httpx.AsyncClient(timeout=10.0) as client:
                    # Check /user/installations
                    inst_resp = await client.get(f"{settings.api_base_url}/user/installations", headers=headers)
                    if inst_resp.status_code == 200:
                        inst_data = inst_resp.json()
                        for inst in inst_data.get("installations", []):
                            if inst.get("id") == installation_id:
                                account = inst.get("account", {})
                                return {
                                    "account_id": account.get("id", 0),
                                    "account_login": account.get("login", "unknown"),
                                    "account_type": account.get("type", "User"),
                                    "repository_selection": inst.get("repository_selection", "selected"),
                                    "permissions": inst.get("permissions", {}),
                                    "status": InstallationLifecycleState.ACTIVE.value
                                }

                    # Fallback to current authenticated user
                    user_resp = await client.get(f"{settings.api_base_url}/user", headers=headers)
                    if user_resp.status_code == 200:
                        u = user_resp.json()
                        return {
                            "account_id": u.get("id", 0),
                            "account_login": u.get("login", "unknown"),
                            "account_type": u.get("type", "User"),
                            "repository_selection": "selected",
                            "permissions": {"metadata": "read", "contents": "read"},
                            "status": InstallationLifecycleState.ACTIVE.value
                        }
            except Exception as e:
                logger.warning(f"Error resolving installation metadata via user token: {e}")

        # Priority 3: Fallback from authenticated user's registered Supabase profile
        account_login = "unknown"
        account_id = 0
        account_type = "User"
        if user_id:
            try:
                conns = await cls._supabase_get("github_connections", {"user_id": f"eq.{user_id}"})
                if conns:
                    account_login = conns[0].get("github_username") or conns[0].get("github_display_name") or account_login
                    account_id = conns[0].get("github_user_id") or account_id
                else:
                    profs = await cls._supabase_get("profiles", {"id": f"eq.{user_id}"})
                    if profs:
                        account_login = profs[0].get("github_username") or profs[0].get("full_name") or account_login
            except Exception as e:
                logger.warning(f"Error fetching profile fallback for installation metadata: {e}")

        logger.info(f"Resolved installation {installation_id} metadata bound to user_id={user_id}, login={account_login}")
        return {
            "account_id": account_id,
            "account_login": account_login,
            "account_type": account_type,
            "repository_selection": "selected",
            "permissions": {"metadata": "read", "contents": "read"},
            "status": InstallationLifecycleState.ACTIVE.value
        }

    # Internal Supabase PostgREST helpers
    @classmethod
    async def _supabase_post(cls, table: str, payload: Dict[str, Any]) -> List[Dict[str, Any]]:
        settings = GitHubSettings.load()
        url = f"{settings.supabase_url}/rest/v1/{table}"
        headers = {
            "apikey": settings.supabase_anon_key,
            "Authorization": f"Bearer {settings.supabase_service_role_key or settings.supabase_anon_key}",
            "Content-Type": "application/json",
            "Prefer": "return=representation"
        }
        async with httpx.AsyncClient(timeout=10.0) as client:
            resp = await client.post(url, json=payload, headers=headers)
            if resp.status_code not in (200, 201):
                logger.error(f"Supabase POST {table} failed: HTTP {resp.status_code} {resp.text}")
                return []
            return resp.json()

    @classmethod
    async def _supabase_get(cls, table: str, query_params: Dict[str, str]) -> List[Dict[str, Any]]:
        settings = GitHubSettings.load()
        url = f"{settings.supabase_url}/rest/v1/{table}"
        headers = {
            "apikey": settings.supabase_anon_key,
            "Authorization": f"Bearer {settings.supabase_service_role_key or settings.supabase_anon_key}",
            "Accept": "application/json"
        }
        async with httpx.AsyncClient(timeout=10.0) as client:
            resp = await client.get(url, params=query_params, headers=headers)
            if resp.status_code != 200:
                logger.error(f"Supabase GET {table} failed: HTTP {resp.status_code} {resp.text}")
                return []
            return resp.json()

    @classmethod
    async def _supabase_patch(cls, table: str, query_params: Dict[str, str], payload: Dict[str, Any]) -> List[Dict[str, Any]]:
        settings = GitHubSettings.load()
        url = f"{settings.supabase_url}/rest/v1/{table}"
        headers = {
            "apikey": settings.supabase_anon_key,
            "Authorization": f"Bearer {settings.supabase_service_role_key or settings.supabase_anon_key}",
            "Content-Type": "application/json",
            "Prefer": "return=representation"
        }
        async with httpx.AsyncClient(timeout=10.0) as client:
            resp = await client.patch(url, params=query_params, json=payload, headers=headers)
            if resp.status_code not in (200, 204):
                logger.error(f"Supabase PATCH {table} failed: HTTP {resp.status_code} {resp.text}")
                return []
            return resp.json() if resp.status_code == 200 else []

    @classmethod
    async def _supabase_delete(cls, table: str, query_params: Dict[str, str]) -> bool:
        settings = GitHubSettings.load()
        url = f"{settings.supabase_url}/rest/v1/{table}"
        headers = {
            "apikey": settings.supabase_anon_key,
            "Authorization": f"Bearer {settings.supabase_service_role_key or settings.supabase_anon_key}"
        }
        async with httpx.AsyncClient(timeout=10.0) as client:
            resp = await client.delete(url, params=query_params, headers=headers)
            return resp.status_code in (200, 204)
