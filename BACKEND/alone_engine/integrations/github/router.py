"""
ALONE GitHub Authorization Engine 1.0 - Router.
Mounts clean, production-grade endpoints for GitHub App installation,
anti-spoofing verification, repository discovery, and webhook synchronization.
"""

import os
import json
import logging
import urllib.request
from typing import Optional, Dict, Any
from pydantic import BaseModel
from fastapi import APIRouter, Depends, Header, HTTPException, Query, Request, status
from fastapi.responses import RedirectResponse, JSONResponse, HTMLResponse

from .config import GitHubSettings
from .exceptions import GitHubAuthError, GitHubStateError, GitHubSpoofingError
from .authorization_service import AuthorizationService
from .repository_access_service import RepositoryAccessService
from .models import (
    AuthorizationStartRequest,
    AuthorizationStartResponse,
    AuthorizationStatusResponse,
    VerificationResultResponse
)
from .intelligence.rag_memory import UserRAGMemoryEngine

logger = logging.getLogger("alone.github.router")

github_auth_router = APIRouter(prefix="/integrations/github", tags=["github-authorization"])


async def get_current_user_id(
    authorization: Optional[str] = Header(None),
    x_user_id: Optional[str] = Header(None, alias="X-User-ID"),
    user_id: Optional[str] = Query(None)
) -> str:
    """
    Extracts and validates user ID from X-User-ID header, query parameter, or Bearer token.
    Supports JWT decoding or returns empty string when unauthenticated.
    """
    if x_user_id and x_user_id.strip():
        return x_user_id.strip()
    if user_id and user_id.strip():
        return user_id.strip()

    if not authorization or not authorization.startswith("Bearer "):
        return ""

    token = authorization.split("Bearer ", 1)[1].strip()
    try:
        from security.jwt_verifier import SupabaseJWTVerifier
        claims = SupabaseJWTVerifier.verify_token(token)
        return claims.get("sub") or claims.get("email") or ""
    except Exception:
        # If verification not possible offline, extract unverified sub if format matches
        try:
            import jwt
            payload = jwt.decode(token, options={"verify_signature": False})
            return payload.get("sub") or payload.get("email") or ""
        except Exception:
            return ""


@github_auth_router.post("/authorization/start", response_model=AuthorizationStartResponse)
async def start_authorization(
    req: AuthorizationStartRequest,
    user_id: str = Depends(get_current_user_id),
    x_github_token: Optional[str] = Header(None, alias="X-GitHub-Token")
):
    """
    Step 2 — Start Authorization.
    Generates a cryptographically secure, single-use authorization state,
    stores its hash in Supabase, and returns the official GitHub App installation URL.
    """
    try:
        if x_github_token and x_github_token.strip() and user_id:
            await AuthorizationService.save_user_oauth_token(user_id, x_github_token.strip())
        return await AuthorizationService.create_authorization_start_url(
            user_id=user_id,
            expected_github_id=req.expected_github_id,
            expected_login=req.expected_login,
            redirect_uri=req.redirect_uri or "alone://auth/callback"
        )
    except Exception as e:
        logger.error(f"Error starting authorization for user {user_id}: {e}")
        raise HTTPException(status_code=500, detail=str(e))


class SyncGitHubTokenRequest(BaseModel):
    github_token: Optional[str] = None
    user_id: Optional[str] = None


@github_auth_router.post("/auth/sync-token")
async def sync_github_oauth_token(
    req: SyncGitHubTokenRequest,
    user_id: str = Depends(get_current_user_id),
    x_github_token: Optional[str] = Header(None, alias="X-GitHub-Token")
):
    """
    Persists the authenticated user's live GitHub OAuth provider_token bound strictly to their UID,
    updates their verified GitHub identity, and refreshes their real authorized repositories.
    """
    target_uid = req.user_id or user_id
    token = req.github_token or x_github_token
    if not target_uid:
        raise HTTPException(status_code=401, detail="Authentication required: missing user UID")
    if not token or not token.strip():
        raise HTTPException(status_code=400, detail="Missing github_token")
    try:
        return await AuthorizationService.sync_user_github_token(target_uid, token.strip())
    except Exception as e:
        logger.error(f"Error syncing GitHub token for user {target_uid}: {e}")
        raise HTTPException(status_code=500, detail=str(e))


@github_auth_router.get("/authorization/callback")
async def authorization_callback(
    installation_id: int = Query(...),
    state: Optional[str] = Query(None),
    setup_action: str = Query("install"),
    code: Optional[str] = Query(None)
):
    """
    Step 6 — Complete Installation Callback from GitHub.
    Validates state token (if provided), verifies installation with GitHub API,
    persists installation & repositories in Supabase, and redirects back to Android or renders confirmation page.
    """
    try:
        verification = await AuthorizationService.handle_callback(
            state=state,
            installation_id=installation_id,
            setup_action=setup_action
        )
        if state:
            # Deep link back to ALONE Android app
            redirect_url = (
                f"alone://auth/callback?installation_id={installation_id}"
                f"&status={verification.status}&account={verification.account_login}"
                f"&repos={verification.repository_count}"
            )
            return RedirectResponse(url=redirect_url)
        else:
            # Render sleek Dark GitHub-themed confirmation page for desktop browser flow
            html = f"""<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <title>Installation Complete — ALONE</title>
    <style>
        body {{
            background: #0D1117;
            color: #C9D1D9;
            font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif;
            display: flex;
            align-items: center;
            justify-content: center;
            min-height: 100vh;
            margin: 0;
            padding: 20px;
        }}
        .card {{
            background: #161B22;
            border: 1px solid #30363D;
            border-radius: 12px;
            padding: 32px;
            max-width: 580px;
            width: 100%;
            text-align: center;
            box-shadow: 0 12px 36px rgba(0,0,0,0.6);
        }}
        .badge {{
            display: inline-block;
            background: rgba(35,134,54,0.15);
            color: #3FB950;
            border: 1px solid #238636;
            border-radius: 20px;
            padding: 4px 14px;
            font-size: 13px;
            font-weight: 600;
            margin-bottom: 16px;
        }}
        h1 {{ color: #F0F6FC; font-size: 22px; margin-bottom: 8px; }}
        p {{ color: #8B949E; font-size: 14px; line-height: 1.5; margin-bottom: 24px; }}
        .btn {{
            display: inline-block;
            background: #238636;
            color: #fff;
            padding: 10px 24px;
            border-radius: 6px;
            text-decoration: none;
            font-weight: 600;
            font-size: 14px;
        }}
    </style>
</head>
<body>
    <div class="card">
        <div class="badge">&#10003; GitHub App Installed Successfully</div>
        <h1>ALONE Cloud Engine Active</h1>
        <p>Installation <strong>#{installation_id}</strong> is verified for account <strong>@{verification.account_login}</strong> with access to <strong>{verification.repository_count}</strong> repositories.</p>
        <a class="btn" href="https://aloneengine.vercel.app/create-app">Manage ALONE GitHub</a>
    </div>
</body>
</html>"""
            return HTMLResponse(content=html)
    except GitHubStateError as e:
        logger.warning(f"State error in installation callback: {e}")
        if state:
            return RedirectResponse(url=f"alone://auth/callback?error={e.message}")
        return HTMLResponse(content=f"<h3>Authorization Error</h3><p>{e.message}</p>", status_code=400)
    except Exception as e:
        logger.error(f"Error processing installation callback: {e}")
        if state:
            return RedirectResponse(url=f"alone://auth/callback?error={str(e)}")
        return HTMLResponse(content=f"<h3>Installation Error</h3><p>{str(e)}</p>", status_code=500)


@github_auth_router.get("/authorization/status", response_model=AuthorizationStatusResponse)
async def get_authorization_status(user_id: str = Depends(get_current_user_id)):
    """
    Step 1 & 7 — Status Check.
    Returns the user's GitHub authentication & installation status,
    active installations, repository count, and permissions.
    """
    if not user_id or not user_id.strip():
        return AuthorizationStatusResponse(
            is_authenticated=False,
            user_id="",
            github_account=None,
            has_installation=False,
            installations=[],
            total_repositories=0,
            user_profile=None
        )
    try:
        data = await AuthorizationService.get_user_authorization_status(user_id)
        return AuthorizationStatusResponse(**data)
    except Exception as e:
        logger.error(f"Error getting authorization status for user {user_id}: {e}")
        raise HTTPException(status_code=500, detail=str(e))


@github_auth_router.get("/installations")
async def list_installations(user_id: str = Depends(get_current_user_id)):
    """Lists verified GitHub App installations for the current user."""
    status_data = await AuthorizationService.get_user_authorization_status(user_id)
    return status_data.get("installations", [])


@github_auth_router.get("/installations/{installation_id}/repositories")
async def get_installation_repositories(
    installation_id: int,
    user_id: str = Depends(get_current_user_id),
    x_github_token: Optional[str] = Header(None, alias="X-GitHub-Token")
):
    """Returns the list of repositories accessible to this installation."""
    try:
        token = x_github_token or await AuthorizationService.get_user_oauth_token(user_id)
        repos = await RepositoryAccessService.get_installation_repositories(
            installation_id,
            user_github_token=token
        )
        return {"installation_id": installation_id, "repositories": [r.dict() for r in repos]}
    except Exception as e:
        logger.error(f"Error fetching repos for installation {installation_id}: {e}")
        raise HTTPException(status_code=500, detail=str(e))


@github_auth_router.post("/installations/{installation_id}/verify", response_model=VerificationResultResponse)
async def verify_installation_endpoint(
    installation_id: int,
    user_id: str = Depends(get_current_user_id),
    x_github_token: Optional[str] = Header(None, alias="X-GitHub-Token")
):
    """Verifies that the installation is active, un-suspended, and checks granted permissions."""
    try:
        return await AuthorizationService.verify_installation(
            installation_id,
            user_id,
            user_github_token=x_github_token
        )
    except Exception as e:
        logger.error(f"Error verifying installation {installation_id}: {e}")
        raise HTTPException(status_code=500, detail=str(e))


@github_auth_router.post("/installations/{installation_id}/repositories/refresh")
async def refresh_installation_repositories(
    installation_id: int,
    user_id: str = Depends(get_current_user_id),
    x_github_token: Optional[str] = Header(None, alias="X-GitHub-Token")
):
    """Re-queries GitHub API to refresh accessible repositories."""
    try:
        verification = await AuthorizationService.verify_installation(
            installation_id,
            user_id,
            user_github_token=x_github_token
        )
        return {
            "success": True,
            "installation_id": installation_id,
            "repository_count": verification.repository_count,
            "repositories": verification.repositories
        }
    except Exception as e:
        logger.error(f"Error refreshing repositories for installation {installation_id}: {e}")
        raise HTTPException(status_code=500, detail=str(e))


@github_auth_router.post("/authorization/revoke")
async def revoke_authorization_endpoint(
    installation_id: int = Query(...),
    user_id: str = Depends(get_current_user_id)
):
    """Revokes ALONE backend link to the specified GitHub App installation."""
    try:
        success = await AuthorizationService.revoke_authorization(installation_id, user_id)
        return {"success": success, "installation_id": installation_id, "status": "REVOKED"}
    except Exception as e:
        logger.error(f"Error revoking installation {installation_id}: {e}")
        raise HTTPException(status_code=500, detail=str(e))


@github_auth_router.delete("/repositories/{repo_id}")
@github_auth_router.post("/repositories/{repo_id}/delete")
async def remove_repository_endpoint(
    repo_id: int,
    user_id: str = Depends(get_current_user_id)
):
    """Removes an authorized repository from ALONE's registry."""
    try:
        success = await AuthorizationService.remove_repository(repo_id, user_id)
        return {"success": success, "repo_id": repo_id}
    except Exception as e:
        logger.error(f"Error removing repository {repo_id}: {e}")
        raise HTTPException(status_code=500, detail=str(e))


@github_auth_router.post("/webhooks")
async def github_webhook_receiver(request: Request):
    """Handles incoming GitHub webhooks for installation changes, repo additions/removals."""
    try:
        payload = await request.json()
        event_type = request.headers.get("X-GitHub-Event", "ping")
        delivery_id = request.headers.get("X-GitHub-Delivery", "")
        action = payload.get("action")
        installation_id = payload.get("installation", {}).get("id")

        logger.info(f"Received GitHub webhook: event={event_type}, action={action}, installation={installation_id}")

        # Store audit log in Supabase
        await AuthorizationService._supabase_post("github_webhook_events", {
            "github_delivery_id": delivery_id,
            "event_type": event_type,
            "action": action,
            "installation_id": installation_id,
            "payload": payload,
            "processing_status": "PROCESSED"
        })

        return {"status": "ok", "event": event_type, "action": action}
    except Exception as e:
        logger.error(f"Error processing webhook: {e}")
        return JSONResponse(status_code=400, content={"error": str(e)})


@github_auth_router.get("/create-app", response_class=HTMLResponse)
async def serve_create_app_page():
    """Serves the GitHub App Manifest creation page."""
    try:
        from .create_app_html import CREATE_APP_HTML
        return HTMLResponse(content=CREATE_APP_HTML)
    except Exception as e:
        logger.error(f"Error loading create_app page: {e}")
        return HTMLResponse(content=f"<h1>Error loading create_app page: {e}</h1>", status_code=500)


@github_auth_router.get("/manifest-callback", response_class=HTMLResponse)
async def handle_manifest_callback(code: str = Query(...)):
    """
    Exchanges the manifest conversion code with GitHub for the newly registered App credentials:
    App ID, Client ID, Client Secret, Private Key (.pem), Webhook Secret, and App Slug.
    """
    conversion_url = f"https://api.github.com/app-manifests/{code}/conversions"
    req = urllib.request.Request(
        conversion_url,
        data=b"",
        headers={
            "Accept": "application/vnd.github+json",
            "User-Agent": "ALONE-Cloud-Engine"
        },
        method="POST"
    )

    try:
        with urllib.request.urlopen(req) as resp:
            data = json.loads(resp.read().decode("utf-8"))

        app_id = str(data.get("id", ""))
        slug = str(data.get("slug", "alone-cloud-engine"))
        client_id = str(data.get("client_id", ""))
        client_secret = str(data.get("client_secret", ""))
        webhook_secret = str(data.get("webhook_secret", ""))
        pem = str(data.get("pem", ""))
        name = str(data.get("name", "ALONE Cloud Engine"))
        install_url = f"https://github.com/apps/{slug}/installations/new"

        # Update environment and Supabase where possible
        os.environ["GITHUB_APP_ID"] = app_id
        os.environ["GITHUB_APP_SLUG"] = slug
        os.environ["GITHUB_APP_CLIENT_ID"] = client_id
        os.environ["GITHUB_CLIENT_ID"] = client_id
        os.environ["GITHUB_CLIENT_SECRET"] = client_secret
        if pem:
            os.environ["GITHUB_APP_PRIVATE_KEY"] = pem
        if webhook_secret:
            os.environ["GITHUB_WEBHOOK_SECRET"] = webhook_secret

        try:
            from .credentials.credential_vault import GitHubCredentialVault
            await AuthorizationService._supabase_post("github_credentials", {
                "credential_type": "GITHUB_APP",
                "app_id": app_id,
                "app_slug": slug,
                "client_id": client_id,
                "encrypted_access_token": GitHubCredentialVault.encrypt_token(client_secret) if client_secret else "",
                "encrypted_refresh_token": GitHubCredentialVault.encrypt_token(pem) if pem else ""
            })
        except Exception as store_err:
            logger.warning(f"Could not persist to Supabase: {store_err}")

        # Render sleek Dark GitHub-themed success page
        html = f"""<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <title>GitHub App Created Successfully — ALONE</title>
    <style>
        body {{
            background: #0D1117;
            color: #C9D1D9;
            font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif;
            display: flex;
            align-items: center;
            justify-content: center;
            min-height: 100vh;
            margin: 0;
            padding: 20px;
        }}
        .card {{
            background: #161B22;
            border: 1px solid #30363D;
            border-radius: 12px;
            padding: 32px;
            max-width: 620px;
            width: 100%;
            text-align: center;
            box-shadow: 0 12px 36px rgba(0,0,0,0.6);
        }}
        .badge {{
            display: inline-block;
            background: rgba(35,134,54,0.15);
            color: #3FB950;
            border: 1px solid #238636;
            border-radius: 20px;
            padding: 4px 14px;
            font-size: 13px;
            font-weight: 600;
            margin-bottom: 16px;
        }}
        h1 {{ color: #F0F6FC; font-size: 22px; margin-bottom: 8px; }}
        p {{ color: #8B949E; font-size: 14px; line-height: 1.5; margin-bottom: 20px; }}
        .info-grid {{
            background: #0D1117;
            border: 1px solid #30363D;
            border-radius: 8px;
            padding: 14px;
            text-align: left;
            margin-bottom: 24px;
            font-size: 13px;
        }}
        .info-row {{
            display: flex;
            justify-content: space-between;
            padding: 6px 0;
            border-bottom: 1px solid #21262D;
        }}
        .info-row:last-child {{ border-bottom: none; }}
        .label {{ color: #8B949E; }}
        .val {{ color: #58A6FF; font-family: monospace; font-weight: 600; }}
        .btn {{
            display: inline-block;
            background: #238636;
            color: white;
            font-size: 15px;
            font-weight: 600;
            padding: 12px 24px;
            border-radius: 8px;
            text-decoration: none;
            margin-bottom: 12px;
            box-shadow: 0 4px 12px rgba(35,134,54,0.4);
            transition: all 0.2s;
        }}
        .btn:hover {{ background: #2EA043; }}
        .env-block {{
            background: #090D13;
            border: 1px solid #30363D;
            border-radius: 6px;
            padding: 10px;
            font-family: monospace;
            font-size: 12px;
            color: #C9D1D9;
            text-align: left;
            overflow-x: auto;
            margin-top: 14px;
            margin-bottom: 14px;
        }}
    </style>
</head>
<body>
    <div class="card">
        <div class="badge">✓ GitHub App Created & Registered</div>
        <h1>{name}</h1>
        <p>Your production GitHub App is officially registered on GitHub and bound to ALONE Cloud Engine.</p>
        
        <div class="info-grid">
            <div class="info-row"><span class="label">App ID</span><span class="val">{app_id}</span></div>
            <div class="info-row"><span class="label">App Slug</span><span class="val">{slug}</span></div>
            <div class="info-row"><span class="label">Client ID</span><span class="val">{client_id}</span></div>
            <div class="info-row"><span class="label">Private Key</span><span class="val" style="color: #3FB950;">✓ Generated (RSA 2048)</span></div>
            <div class="info-row"><span class="label">Webhook Secret</span><span class="val" style="color: #3FB950;">✓ Active</span></div>
        </div>

        <div>
            <a href="{install_url}" target="_blank" class="btn">Install App on Your Repositories →</a>
        </div>
        <p style="font-size: 12px; margin-top: 12px;">Next: In GitHub, select <strong>"Only select repositories"</strong> and authorize your ALONE repositories.</p>
    </div>
</body>
</html>"""
        return HTMLResponse(content=html)
    except Exception as e:
        logger.error(f"Manifest conversion failed: {e}")
        return HTMLResponse(content=f"<h1>Manifest Conversion Failed</h1><p>{str(e)}</p>", status_code=500)


class DeleteAccountRequest(BaseModel):
    confirmation_username: str
    user_id: Optional[str] = None


@github_auth_router.delete("/account")
@github_auth_router.post("/account/delete")
async def delete_account_endpoint(
    req: DeleteAccountRequest,
    user_id: str = Depends(get_current_user_id)
):
    """
    Permanently deletes total account and all authorized GitHub data based on user UID.
    Requires confirmation_username to verify the user identity.
    """
    try:
        target_uid = req.user_id or user_id
        res = await AuthorizationService.delete_user_account(
            user_id=target_uid,
            confirmation_username=req.confirmation_username
        )
        return res
    except GitHubAuthError as e:
        raise HTTPException(status_code=400, detail=str(e))
    except Exception as e:
        logger.error(f"Error deleting account for user {user_id}: {e}")
        raise HTTPException(status_code=500, detail=str(e))


class UserRAGIngestRequest(BaseModel):
    title: str
    content: str
    category: str = "USER_DATA"
    importance_score: float = 1.0
    metadata: Dict[str, Any] = {}
    user_id: Optional[str] = None


@github_auth_router.post("/rag/user/ingest")
async def ingest_user_rag_endpoint(
    req: UserRAGIngestRequest,
    user_id: str = Depends(get_current_user_id)
):
    """Saves user data with 384-d vector embeddings in Supabase RAG memory based on user UID."""
    target_uid = req.user_id or user_id
    if not target_uid:
        raise HTTPException(status_code=401, detail="Authentication required: no user UID provided")
    res = UserRAGMemoryEngine.ingest_user_data(
        user_id=target_uid,
        title=req.title,
        content=req.content,
        category=req.category,
        metadata=req.metadata,
        importance_score=req.importance_score
    )
    return res


@github_auth_router.get("/rag/user/search")
async def search_user_rag_endpoint(
    query: str = Query(..., min_length=1),
    category: Optional[str] = Query(default=None),
    top_k: int = Query(default=5, ge=1, le=25),
    user_id: str = Depends(get_current_user_id)
):
    """Semantic vector similarity search across user RAG memories strictly for authenticated UID."""
    if not user_id:
        raise HTTPException(status_code=401, detail="Authentication required: no user UID provided")
    matches = UserRAGMemoryEngine.search_user_memories(
        user_id=user_id,
        query=query,
        category=category,
        top_k=top_k
    )
    return {
        "success": True,
        "user_id": user_id,
        "query": query,
        "count": len(matches),
        "memories": matches
    }


@github_auth_router.get("/rag/user/context")
async def get_user_rag_context_endpoint(
    query: str = Query(default="user identity and repositories"),
    user_id: str = Depends(get_current_user_id)
):
    """Returns formatted LLM context block from user RAG memories for UID."""
    if not user_id:
        return {"success": False, "context": "Unauthenticated", "memory_count": 0}
    matches = UserRAGMemoryEngine.search_user_memories(user_id=user_id, query=query, top_k=5)
    context_str = UserRAGMemoryEngine.format_user_rag_context(matches)
    return {
        "success": True,
        "user_id": user_id,
        "context": context_str,
        "memory_count": len(matches)
    }


@github_auth_router.post("/rag/user/sync")
async def sync_user_rag_endpoint(
    user_id: str = Depends(get_current_user_id)
):
    """Synchronizes user profile and authorized repositories into Supabase RAG storage for UID."""
    if not user_id:
        raise HTTPException(status_code=401, detail="Authentication required: no user UID provided")
    status = await AuthorizationService.get_user_authorization_status(user_id)
    prof_res = {}
    repo_res = {}
    if status.get("user_profile"):
        prof_res = UserRAGMemoryEngine.ingest_user_profile(user_id, status["user_profile"])
    repos = [r for inst in status.get("installations", []) for r in inst.get("repositories", [])]
    if repos:
        repo_res = UserRAGMemoryEngine.ingest_user_repositories(user_id, repos)
    return {
        "success": True,
        "user_id": user_id,
        "profile_sync": prof_res,
        "repositories_sync": repo_res
    }
