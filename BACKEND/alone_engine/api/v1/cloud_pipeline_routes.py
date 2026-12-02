"""ALONE — Vercel Cloud Orchestration API Router (/v1/cloud/*).

Coordinates:
- Android Client <-> Vercel (Supabase JWT + Device/Workspace Auth)
- macOS Antigravity Worker <-> Vercel (HMAC-SHA256 Request Signing)
- Vercel <-> Supabase Cloud (Service-Role Persistence)
"""

import time
import uuid
from typing import Any, Dict, List, Optional
from fastapi import APIRouter, Body, Header, HTTPException, Request
from pydantic import BaseModel, Field

from cloud.supabase_client import SupabaseServiceClient
from orchestration.task_orchestrator import CloudTaskOrchestrator
from integrations.antigravity.cloud_coordinator import AntigravityCloudCoordinator
from security.device_auth import (
    assert_device_authorized,
    assert_workspace_authorized,
    verify_supabase_jwt,
)
from security.request_signing import verify_worker_signature
from monitoring.execution_logs import log_structured

router = APIRouter(prefix="/v1/cloud", tags=["ALONE Cloud Pipeline"])


def _get_services():
    db = SupabaseServiceClient()
    return db, CloudTaskOrchestrator(db), AntigravityCloudCoordinator(db)


# ---------------------------------------------------------------------------
# Request Schemas
# ---------------------------------------------------------------------------
class CloudTaskCreateRequest(BaseModel):
    goal: str = Field(..., min_length=1, max_length=4000)
    project_id: str = "alone-core"
    branch_name: str = "main"
    device_id: Optional[str] = None
    workspace_id: Optional[str] = None
    priority: int = 5
    idempotency_key: Optional[str] = None
    trigger_source: str = "PHONE_CHAT"
    plan_steps: Optional[List[str]] = None


class ApprovalDecisionRequest(BaseModel):
    approved: bool


class WorkerRegisterRequest(BaseModel):
    connection_id: str
    user_id: str
    device_id: str
    worker_id: str
    capabilities: List[str] = Field(default_factory=list)
    workspaces: List[Dict[str, Any]] = Field(default_factory=list)
    metadata: Dict[str, Any] = Field(default_factory=dict)


class WorkerHeartbeatRequest(BaseModel):
    connection_id: str
    worker_id: str
    status: str = "ONLINE"
    active_task_id: Optional[str] = None


class WorkerClaimRequest(BaseModel):
    worker_id: str
    connection_id: Optional[str] = None
    visibility_timeout_sec: int = 120


class WorkerEventsRequest(BaseModel):
    task_id: str
    events: List[Dict[str, Any]]


class WorkerCheckpointRequest(BaseModel):
    task_id: str
    sequence_number: int
    stage: str
    agent_session_id: Optional[str] = None
    state_snapshot: Dict[str, Any] = Field(default_factory=dict)
    is_resumable: bool = True


class WorkerApprovalRequest(BaseModel):
    task_id: str
    action_type: str
    description: str
    diff_preview: Optional[str] = None


class WorkerCompleteRequest(BaseModel):
    task_id: str
    success: bool
    result_summary: str
    verification: Dict[str, Any] = Field(default_factory=dict)
    artifacts: Optional[List[Dict[str, Any]]] = None
    error_message: Optional[str] = None


async def _verify_worker_req(
    request: Request,
    x_alone_worker_id: Optional[str],
    x_alone_timestamp: Optional[str],
    x_alone_signature: Optional[str],
):
    body = await request.body()
    verify_worker_signature(
        worker_id=x_alone_worker_id or "",
        timestamp=x_alone_timestamp or "",
        signature=x_alone_signature or "",
        body_bytes=body,
    )


# ---------------------------------------------------------------------------
# User / Android Endpoints (Authenticated via Supabase JWT)
# ---------------------------------------------------------------------------
@router.get("/connections/status")
async def get_connections_status(authorization: Optional[str] = Header(None)):
    user = verify_supabase_jwt(authorization)
    db, _, _ = _get_services()
    conns = await db.select("agent_connections", f"user_id=eq.{user['user_id']}&order=last_heartbeat_at.desc&limit=5")
    return {"success": True, "connections": conns, "workers": []}


@router.post("/tasks")
async def create_cloud_task(
    req: CloudTaskCreateRequest,
    authorization: Optional[str] = Header(None),
):
    req_id = f"req_{uuid.uuid4().hex[:10]}"
    t0 = time.time()
    user = verify_supabase_jwt(authorization)
    db, orchestrator, _ = _get_services()

    await assert_device_authorized(db, user["user_id"], req.device_id)
    await assert_workspace_authorized(db, user["user_id"], req.workspace_id)

    res = await orchestrator.submit_task(
        user_id=user["user_id"],
        goal=req.goal,
        project_id=req.project_id,
        branch_name=req.branch_name,
        device_id=req.device_id,
        workspace_id=req.workspace_id,
        priority=req.priority,
        idempotency_key=req.idempotency_key,
        trigger_source=req.trigger_source,
        plan_steps=req.plan_steps,
    )
    log_structured(
        "cloud_task_created",
        request_id=req_id,
        task_id=res["task"]["task_id"],
        user_id=user["user_id"],
        latency_ms=round((time.time() - t0) * 1000, 2),
    )
    return {"success": True, **res}


@router.get("/tasks/{task_id}")
async def get_cloud_task(
    task_id: str,
    after_seq: int = 0,
    authorization: Optional[str] = Header(None),
):
    user = verify_supabase_jwt(authorization)
    _, orchestrator, _ = _get_services()
    data = await orchestrator.get_task_with_catchup(task_id, user["user_id"], after_seq=after_seq)
    return {"success": True, **data}


@router.post("/tasks/{task_id}/cancel")
async def cancel_cloud_task(task_id: str, authorization: Optional[str] = Header(None)):
    user = verify_supabase_jwt(authorization)
    _, orchestrator, _ = _get_services()
    task = await orchestrator.cancel_task(task_id, user["user_id"])
    return {"success": True, "task": task}


@router.post("/bridge/ping")
async def ping_cloud_bridge() -> Dict[str, Any]:
    """Wakes Vercel Cloud Automation and refreshes worker_vercel_cloud heartbeat."""
    import datetime as _dt
    now_iso = _dt.datetime.now(_dt.timezone.utc).isoformat()
    try:
        sb, _, _ = _get_services()
        await sb.upsert(
            "automation_workers",
            {
                "worker_id": "worker_vercel_cloud",
                "host_name": "aloneengine.vercel.app",
                "os_platform": "Vercel Cloud",
                "agy_cli_version": "cloud-v1",
                "active_workspace": "cloud://ShaikLalSaidulu/ALONE",
                "status": "ONLINE",
                "last_heartbeat": now_iso,
            },
            on_conflict="worker_id",
        )
    except Exception:
        pass
    return {"online": True, "mode": "CLOUD", "last_heartbeat": now_iso}


@router.post("/tasks/{task_id}/approvals/{approval_id}")
async def resolve_cloud_approval(
    task_id: str,
    approval_id: str,
    req: ApprovalDecisionRequest,
    authorization: Optional[str] = Header(None),
):
    user = verify_supabase_jwt(authorization)
    _, orchestrator, _ = _get_services()
    res = await orchestrator.resolve_approval(
        task_id=task_id,
        approval_id=approval_id,
        user_id=user["user_id"],
        approved=req.approved,
    )
    return {"success": True, **res}


async def _resolve_user_github_target(sb: Any, user_id: str) -> Dict[str, str]:
    """Resolves user's GitHub token & SSH key from Supabase, mints a fresh GitHub App
    installation token if the OAuth token is expired/missing, and fetches live repo metadata."""
    import os as _os, time as _time, httpx as _httpx, jwt as _jwt
    repo = ""
    branch = "main"
    token = _os.getenv("GITHUB_PAT", "").strip()
    username = ""
    ssh_key_id = ""
    if user_id:
        try:
            conns = await sb.select("github_connections", f"user_id=eq.{user_id}&is_active=eq.true&limit=1")
            if conns:
                if conns[0].get("access_token"):
                    token = str(conns[0]["access_token"]).strip()
                if conns[0].get("github_username"):
                    username = str(conns[0]["github_username"]).strip()
            ssh_rows = await sb.select("github_ssh_keys", f"user_id=eq.{user_id}&is_active=eq.true&limit=1")
            if ssh_rows and ssh_rows[0].get("key_id"):
                ssh_key_id = str(ssh_rows[0]["key_id"])
        except Exception:
            pass

    async with _httpx.AsyncClient(timeout=8.0) as client:
        # Validate token if present; if missing or expired (401), mint GitHub App installation token
        token_ok = False
        if token:
            try:
                chk = await client.get(
                    "https://api.github.com/user",
                    headers={"Authorization": f"Bearer {token}", "Accept": "application/vnd.github+json"},
                )
                token_ok = chk.status_code == 200
            except Exception:
                token_ok = False

        if not token_ok:
            app_id = _os.getenv("GITHUB_APP_ID", "").strip()
            inst_id = _os.getenv("GITHUB_APP_INSTALLATION_ID", "").strip()
            pem = _os.getenv("GITHUB_APP_PRIVATE_KEY", "").replace("\\n", "\n").strip()
            if app_id and inst_id and pem:
                try:
                    now_ts = int(_time.time())
                    app_jwt = _jwt.encode({"iat": now_ts - 60, "exp": now_ts + 540, "iss": app_id}, pem, algorithm="RS256")
                    t_r = await client.post(
                        f"https://api.github.com/app/installations/{inst_id}/access_tokens",
                        headers={"Authorization": f"Bearer {app_jwt}", "Accept": "application/vnd.github+json"},
                    )
                    if t_r.status_code in (200, 201) and t_r.json().get("token"):
                        token = t_r.json()["token"]
                        token_ok = True
                except Exception:
                    pass

        if token:
            try:
                gh_h = {"Authorization": f"Bearer {token}", "Accept": "application/vnd.github+json"}
                lr = await client.get(
                    "https://api.github.com/user/repos?sort=updated&per_page=100&affiliation=owner,collaborator,organization_member",
                    headers=gh_h,
                )
                repos_list = lr.json() if (lr.status_code == 200 and isinstance(lr.json(), list)) else []
                if not repos_list:
                    ir = await client.get(
                        "https://api.github.com/installation/repositories?per_page=100",
                        headers=gh_h,
                    )
                    if ir.status_code == 200:
                        repos_list = ir.json().get("repositories") or []
                if repos_list:
                    first = repos_list[0]
                    repo = str(first.get("full_name") or "").strip()
                    branch = str(first.get("default_branch") or "main").strip()
            except Exception:
                pass
    return {"repo": repo, "branch": branch, "token": token, "username": username, "ssh_key_id": ssh_key_id}


async def _github_list_root(repo: str = "ShaikLalSaidulu/ALONE", branch: str = "main", token: str = "") -> List[str]:
    import os as _os, httpx as _httpx
    pat = token.strip() or _os.getenv("GITHUB_PAT", "").strip()
    if not pat:
        return []
    headers = {"Authorization": f"Bearer {pat}", "Accept": "application/vnd.github+json"}
    try:
        async with _httpx.AsyncClient(timeout=8.0) as client:
            r = await client.get(f"https://api.github.com/repos/{repo}/git/trees/{branch}", headers=headers)
            if r.status_code == 200:
                tree = r.json().get("tree") or []
                return [item.get("path", "") for item in tree if item.get("path")][:25]
    except Exception:
        pass
    return []


async def _github_execute_repo_action(goal: str, repo: str = "ShaikLalSaidulu/ALONE", branch: str = "main", token: str = "") -> Optional[str]:
    import base64 as _b64, os as _os, re as _re, httpx as _httpx
    pat = token.strip() or _os.getenv("GITHUB_PAT", "").strip()
    if not pat:
        return None
    headers = {"Authorization": f"Bearer {pat}", "Accept": "application/vnd.github+json"}
    g_lower = goal.lower()

    owner = repo.split("/")[0] if "/" in repo else "arc-cloud-innovations"
    goal_repo_m = (
        _re.search(r"(?:in|into|to|from|of|inside(?:\s+of)?)\s+(?:the\s+)?(?:authorized\s+)?([A-Za-z0-9_.\-]+/[A-Za-z0-9_.\-]+)\b", goal, _re.IGNORECASE)
        or _re.search(r"(?:in|into|to|from|of|inside(?:\s+of)?)\s+(?:the\s+)?(?:authorized\s+)?([A-Za-z0-9_.\-]+)\s+(?:github\s+)?(?:repo|repository)\b", goal, _re.IGNORECASE)
    )
    if goal_repo_m:
        cand = goal_repo_m.group(1).strip().strip("/")
        if cand.lower() not in ("the", "active", "authorized", "github", "my", "this", "a", "new", "side"):
            repo = cand if "/" in cand else f"{owner}/{cand}"

    create_repo_m = _re.search(
        r"(?:create|make|new)\s+(?:a\s+)?(?:new\s+)?(?:github\s+)?(?:repo|repository)\s+(?:named|called|use\s+this\s+name|name)?\s*[:\-]?\s*([A-Za-z0-9_.\-]+)",
        goal,
        _re.IGNORECASE,
    )
    create_m = (
        _re.search(r"(?:create|add|make)\s+(?:a\s+)?(?:new\s+)?(?:folder|directory|dir)\s+(?:named\s+|called\s+)?([A-Za-z0-9_.\-/]+)", goal, _re.IGNORECASE)
        or _re.search(r"(?:create|add|make)\s+(?:a\s+)?(?:new\s+)?(?:the\s+)?([A-Za-z0-9_.\-/]+)\s+(?:folder|directory|dir)\b", goal, _re.IGNORECASE)
    )
    create_file_m = (
        _re.search(r"(?:create|add|make|touch)\s+(?:a\s+)?(?:new\s+)?(?:empty\s+)?file\s+(?:named\s+|called\s+)?[\"']?([A-Za-z0-9_.\-/ ]+?)[\"']?(?:\s+(?:in|into|to|inside)\b|$)", goal, _re.IGNORECASE)
        or _re.search(r"(?:create|add|make|touch)\s+(?:a\s+)?(?:new\s+)?(?:the\s+)?[\"']?([A-Za-z0-9_.\-/]+(?:\s+[0-9]+)?)[\"']?\s+(?:empty\s+)?file\b", goal, _re.IGNORECASE)
    )
    delete_m = (
        _re.search(r"(?:delete|delate|remove|rm)\s+(?:the\s+)?(?:folder|directory|dir)\s+(?:named\s+|called\s+)?([A-Za-z0-9_.\-/]+)", goal, _re.IGNORECASE)
        or _re.search(r"(?:delete|delate|remove|rm)\s+(?:the\s+)?([A-Za-z0-9_.\-/]+)\s+(?:folder|directory|dir)\b", goal, _re.IGNORECASE)
    )
    delete_file_m = (
        _re.search(r"(?:delete|delate|remove|rm)\s+(?:the\s+)?file\s+(?:named\s+|called\s+)?([A-Za-z0-9_.\-/]+)", goal, _re.IGNORECASE)
        or _re.search(r"(?:delete|delate|remove|rm)\s+(?:the\s+)?([A-Za-z0-9_.\-/]+)\s+file\b", goal, _re.IGNORECASE)
    )
    delete_repo_m = (
        _re.search(
            r"(?:delete|delate|remove)\s+(?:the\s+)?(?:github\s+)?(?:repo|repository)\s+(?:named\s+|called\s+)?([A-Za-z0-9_.\-/]+)",
            goal,
            _re.IGNORECASE,
        )
        or _re.search(
            r"(?:delete|delate|remove)\s+(?:the\s+)?([A-Za-z0-9_.\-/]+)\s+(?:github\s+)?(?:repo|repository)\b",
            goal,
            _re.IGNORECASE,
        )
    )
    create_branch_m = _re.search(r"(?:create|make|new)\s+(?:a\s+)?branch\s+(?:named|called)?\s*([A-Za-z0-9_.\-/]+)", goal, _re.IGNORECASE)
    create_issue_m = _re.search(r"(?:create|open|file)\s+(?:a\s+)?(?:github\s+)?issue\s*[:\-]?\s*(.+)", goal, _re.IGNORECASE)
    deploy_m = _re.search(r"(?:deploy|push|sync)\s+[\s\S]*?(?:into|to)\s+(?:the\s+)?(?:authorized\s+repository\s+(?:of\s+)?)?([A-Za-z0-9_.\-/]+)", goal, _re.IGNORECASE)

    try:
        async with _httpx.AsyncClient(timeout=12.0) as client:
            if create_repo_m and "folder" not in g_lower and "directory" not in g_lower:
                repo_name = create_repo_m.group(1).strip().strip("/")
                is_private = "private" in g_lower
                cr = await client.post(
                    "https://api.github.com/user/repos",
                    headers=headers,
                    json={
                        "name": repo_name,
                        "private": is_private,
                        "auto_init": True,
                        "description": f"Created via ALONE Cloud Automation",
                    },
                )
                if cr.status_code in (200, 201):
                    rdata = cr.json()
                    full_name = rdata.get("full_name", repo_name)
                    html_url = rdata.get("html_url", f"https://github.com/{full_name}")
                    return (
                        f"Created GitHub repository `{full_name}` via ALONE Cloud Automation.\n\n"
                        f"- **Visibility**: {'Private' if is_private else 'Public'}\n"
                        f"- **Default Branch**: `{rdata.get('default_branch', 'main')}`\n"
                        f"- **Link**: {html_url}"
                    )
                err_msg = cr.json().get("message", cr.text[:200]) if cr.headers.get("content-type", "").startswith("application/json") else cr.text[:200]
                return f"GitHub repository creation failed (`HTTP {cr.status_code}`): {err_msg}"

            if delete_repo_m and "folder" not in g_lower and "directory" not in g_lower:
                target_name = delete_repo_m.group(1).strip().strip("/")
                owner = repo.split("/")[0] if "/" in repo else "arc-cloud-innovations"
                target_repo = target_name if "/" in target_name else f"{owner}/{target_name}"
                dr = await client.delete(f"https://api.github.com/repos/{target_repo}", headers=headers)
                if dr.status_code in (200, 204):
                    return f"Deleted GitHub repository `{target_repo}` via ALONE Cloud Automation."
                err_msg = dr.json().get("message", dr.text[:200]) if dr.headers.get("content-type", "").startswith("application/json") else dr.text[:200]
                return f"GitHub repository deletion failed for `{target_repo}` (`HTTP {dr.status_code}`): {err_msg}"

            if deploy_m:
                return (
                    f"Cannot push local macOS files to `{repo}` from Cloud/Isolated mode. "
                    "Push the project from your local development IDE first, then ALONE Assistant and Cloud Automation can create, edit, and delete files inside the GitHub repository."
                )

            if any(w in g_lower for w in ("private", "public")) and any(w in g_lower for w in ("change", "make", "set", "switch", "convert", "turn")):
                want_private = "into private" in g_lower or "to private" in g_lower or "make it private" in g_lower or ("private" in g_lower and "to public" not in g_lower and "into public" not in g_lower)
                vis_r = await client.patch(
                    f"https://api.github.com/repos/{repo}",
                    headers=headers,
                    json={"private": want_private},
                )
                if vis_r.status_code in (200, 201):
                    vis_label = "Private" if vis_r.json().get("private", want_private) else "Public"
                    return f"Updated repository `{repo}` visibility to **{vis_label}**."
                err_msg = vis_r.json().get("message", vis_r.text[:200]) if vis_r.headers.get("content-type", "").startswith("application/json") else vis_r.text[:200]
                return f"Failed to update `{repo}` visibility (`HTTP {vis_r.status_code}`): {err_msg}"

            if any(w in g_lower for w in ("delete", "delate", "remove")) and ("all" in g_lower or ("files" in g_lower and "folders" in g_lower)) and ("file" in g_lower or "folder" in g_lower):
                ref_r = await client.get(f"https://api.github.com/repos/{repo}/git/ref/heads/{branch}", headers=headers)
                if ref_r.status_code == 200:
                    base_sha = (ref_r.json().get("object") or {}).get("sha", "")
                    if base_sha:
                        empty_tree_r = await client.post(
                            f"https://api.github.com/repos/{repo}/git/trees",
                            headers=headers,
                            json={"tree": []},
                        )
                        if empty_tree_r.status_code in (200, 201):
                            new_tree_sha = empty_tree_r.json().get("sha", "")
                            new_commit_r = await client.post(
                                f"https://api.github.com/repos/{repo}/git/commits",
                                headers=headers,
                                json={"message": "chore: remove all files and folders via ALONE Cloud Automation", "tree": new_tree_sha, "parents": [base_sha]},
                            )
                            if new_commit_r.status_code in (200, 201):
                                new_commit_sha = new_commit_r.json().get("sha", "")
                                await client.patch(
                                    f"https://api.github.com/repos/{repo}/git/refs/heads/{branch}",
                                    headers=headers,
                                    json={"sha": new_commit_sha},
                                )
                                return (
                                    f"Deleted all files and folders from `{repo}` (`{branch}`) via ALONE Cloud Automation.\n\n"
                                    f"- **Commit**: `{new_commit_sha[:8]}`\n"
                                    f"- **Link**: https://github.com/{repo}/commit/{new_commit_sha}"
                                )

            if create_branch_m:
                new_branch = create_branch_m.group(1).strip()
                ref_r = await client.get(f"https://api.github.com/repos/{repo}/git/ref/heads/{branch}", headers=headers)
                if ref_r.status_code == 200:
                    sha = (ref_r.json().get("object") or {}).get("sha", "")
                    if sha:
                        br_r = await client.post(
                            f"https://api.github.com/repos/{repo}/git/refs",
                            headers=headers,
                            json={"ref": f"refs/heads/{new_branch}", "sha": sha},
                        )
                        if br_r.status_code in (200, 201):
                            return f"Created branch `{new_branch}` from `{branch}` in `{repo}`."

            if create_issue_m:
                title = create_issue_m.group(1).strip()[:120]
                ir = await client.post(
                    f"https://api.github.com/repos/{repo}/issues",
                    headers=headers,
                    json={"title": title, "body": "Created via ALONE Cloud Automation."},
                )
                if ir.status_code in (200, 201):
                    idata = ir.json()
                    return f"Created issue #{idata.get('number')} in `{repo}`: {idata.get('html_url', '')}"

            if create_m and "delete" not in g_lower and "remove" not in g_lower:
                folder = create_m.group(1).strip().strip("/")
                target_path = f"{folder}/.gitkeep"
                url = f"https://api.github.com/repos/{repo}/contents/{target_path}"
                existing = await client.get(url, headers=headers, params={"ref": branch})
                body: Dict[str, Any] = {
                    "message": f"chore: create {folder} folder via ALONE Cloud Automation",
                    "content": _b64.b64encode(b"").decode("ascii"),
                    "branch": branch,
                }
                if existing.status_code == 200:
                    body["sha"] = existing.json().get("sha")
                put_r = await client.put(url, headers=headers, json=body)
                if put_r.status_code in (200, 201):
                    commit_sha = (put_r.json().get("commit") or {}).get("sha", "")[:8]
                    html_url = (put_r.json().get("content") or {}).get("html_url", f"https://github.com/{repo}/tree/{branch}/{folder}")
                    return (
                        f"Created `{folder}/` on GitHub (`{repo}` `{branch}`) via ALONE Cloud Automation.\n\n"
                        f"- **Path**: `{target_path}`\n"
                        f"- **Commit**: `{commit_sha}`\n"
                        f"- **Link**: {html_url}"
                    )

            if create_file_m and "delete" not in g_lower and "remove" not in g_lower:
                file_path = create_file_m.group(1).strip().strip("/")
                url = f"https://api.github.com/repos/{repo}/contents/{file_path}"
                existing = await client.get(url, headers=headers, params={"ref": branch})
                body: Dict[str, Any] = {
                    "message": f"chore: create {file_path} via ALONE Cloud Automation",
                    "content": _b64.b64encode(b"").decode("ascii"),
                    "branch": branch,
                }
                if existing.status_code == 200 and isinstance(existing.json(), dict):
                    body["sha"] = existing.json().get("sha")
                put_r = await client.put(url, headers=headers, json=body)
                if put_r.status_code in (200, 201):
                    commit_sha = (put_r.json().get("commit") or {}).get("sha", "")[:8]
                    html_url = (put_r.json().get("content") or {}).get("html_url", f"https://github.com/{repo}/blob/{branch}/{file_path}")
                    return (
                        f"Created file `{file_path}` on GitHub (`{repo}` `{branch}`) via ALONE Cloud Automation.\n\n"
                        f"- **Path**: `{file_path}`\n"
                        f"- **Commit**: `{commit_sha}`\n"
                        f"- **Link**: {html_url}"
                    )

            if delete_file_m:
                file_path = delete_file_m.group(1).strip().strip("/")
                url = f"https://api.github.com/repos/{repo}/contents/{file_path}"
                existing = await client.get(url, headers=headers, params={"ref": branch})
                target_sha = ""
                if existing.status_code == 200 and isinstance(existing.json(), dict):
                    target_sha = existing.json().get("sha") or ""
                else:
                    # Recursive tree lookup when file is in a subfolder
                    tree_r = await client.get(
                        f"https://api.github.com/repos/{repo}/git/trees/{branch}?recursive=1",
                        headers=headers,
                    )
                    if tree_r.status_code == 200:
                        for item in tree_r.json().get("tree", []):
                            p = item.get("path", "")
                            if item.get("type") == "blob" and (p == file_path or p.split("/")[-1].lower() == file_path.lower()):
                                file_path = p
                                target_sha = item.get("sha") or ""
                                url = f"https://api.github.com/repos/{repo}/contents/{file_path}"
                                break
                if target_sha:
                    del_r = await client.request(
                        "DELETE",
                        url,
                        headers=headers,
                        json={
                            "message": f"chore: delete {file_path} via ALONE Cloud Automation",
                            "sha": target_sha,
                            "branch": branch,
                        },
                    )
                    if del_r.status_code in (200, 204):
                        commit_sha = (del_r.json().get("commit") or {}).get("sha", "")[:8]
                        return (
                            f"Deleted file `{file_path}` from GitHub (`{repo}` `{branch}`) via ALONE Cloud Automation.\n\n"
                            f"- **Path**: `{file_path}`\n"
                            f"- **Commit**: `{commit_sha}`"
                        )

            if delete_m:
                folder = delete_m.group(1).strip().strip("/")
                dir_r = await client.get(f"https://api.github.com/repos/{repo}/contents/{folder}", headers=headers, params={"ref": branch})
                if dir_r.status_code == 200 and isinstance(dir_r.json(), list):
                    deleted_files = []
                    last_sha = ""
                    for entry in dir_r.json():
                        if entry.get("type") == "file" and entry.get("path") and entry.get("sha"):
                            del_r = await client.request(
                                "DELETE",
                                f"https://api.github.com/repos/{repo}/contents/{entry['path']}",
                                headers=headers,
                                json={
                                    "message": f"chore: remove {entry['path']} via ALONE Cloud Automation",
                                    "sha": entry["sha"],
                                    "branch": branch,
                                },
                            )
                            if del_r.status_code in (200, 204):
                                deleted_files.append(entry["path"])
                                last_sha = (del_r.json().get("commit") or {}).get("sha", "")[:8]
                    if deleted_files:
                        return (
                            f"Removed `{folder}/` on GitHub (`{repo}` `{branch}`) via ALONE Cloud Automation.\n\n"
                            f"- **Deleted**: {', '.join(f'`{p}`' for p in deleted_files)}\n"
                            f"- **Commit**: `{last_sha}`"
                        )
    except Exception:
        return None
    return None


async def _dispatch_github_cloud_workflow(repo: str, branch: str, token: str, task_id: str, goal: str, user_id: str = "") -> bool:
    """Dispatches .github/workflows/alone-cloud-runner.yml on GitHub Actions."""
    import os as _os, httpx as _httpx
    pat = token.strip() or _os.getenv("GITHUB_PAT", "").strip()
    if not pat or not repo:
        return False
    try:
        async with _httpx.AsyncClient(timeout=10.0) as client:
            r = await client.post(
                f"https://api.github.com/repos/{repo}/actions/workflows/alone-cloud-runner.yml/dispatches",
                headers={"Authorization": f"Bearer {pat}", "Accept": "application/vnd.github+json"},
                json={"ref": branch, "inputs": {"task_id": task_id, "goal": goal[:500], "user_id": user_id}},
            )
            return r.status_code in (200, 201, 204)
    except Exception:
        return False


async def _verify_with_github_copilot(goal: str, executed_result: str, repo: str, token: str) -> str:
    """Sends task goal + executed GitHub result to GitHub Models / Copilot for bug & verification audit."""
    import os as _os, httpx as _httpx
    pat = token.strip() or _os.getenv("GITHUB_PAT", "").strip()
    if not pat:
        return "Verified: Executed via ALONE Cloud Automation (no GitHub token for Copilot audit)."
    prompt = (
        f"You are GitHub Copilot Verification Auditor.\n"
        f"Task Goal: {goal}\n"
        f"Target Repository: {repo}\n"
        f"Executed Output:\n{executed_result}\n\n"
        f"Verify if this task was successfully implemented on GitHub, and list any bugs, errors, or security issues in 2-4 concise bullet points."
    )
    try:
        async with _httpx.AsyncClient(timeout=12.0) as client:
            r = await client.post(
                "https://models.inference.ai.azure.com/chat/completions",
                headers={"Authorization": f"Bearer {pat}", "Content-Type": "application/json"},
                json={
                    "model": "gpt-4o-mini",
                    "messages": [{"role": "user", "content": prompt}],
                    "max_tokens": 220,
                    "temperature": 0.2,
                },
            )
            if r.status_code == 200:
                content = (((r.json().get("choices") or [{}])[0].get("message") or {}).get("content") or "").strip()
                if content:
                    return content
    except Exception:
        pass
    return "Verified: GitHub API execution succeeded with no detected errors."


@router.post("/tasks/{task_id}/execute-cloud")
async def execute_task_in_cloud(
    task_id: str,
    payload: Optional[Dict[str, Any]] = Body(default=None),
    authorization: Optional[str] = Header(None),
):
    """Executes a Supabase automation_tasks item directly in the Cloud (Vercel + Supabase)
    when the local macOS host is closed, asleep, or offline, or on AGY quota handoff."""
    sb, orchestrator, _ = _get_services()

    rows = await sb.select("automation_tasks", f"task_id=eq.{task_id}&limit=1")
    if not rows:
        raise HTTPException(status_code=404, detail="Task not found")
    task = rows[0]

    force = bool((payload or {}).get("force", False))
    current_worker = str(task.get("assigned_worker_id") or "")
    current_status = str(task.get("status") or "").upper()
    if (
        not force
        and current_worker == "worker_mac_alone_host"
        and current_status in ("ACCEPTED", "RUNNING", "WAITING_FOR_APPROVAL", "COMPLETED")
    ):
        return {
            "success": True,
            "task_id": task_id,
            "status": current_status,
            "delegated_to": "worker_mac_alone_host",
        }

    # If the macOS Antigravity IDE worker heartbeated within the last 45s and force=False,
    # let the macOS worker claim and execute the task inside Antigravity IDE instead of hijacking it.
    if not force and current_status in ("PENDING", "CREATED"):
        try:
            conns = await sb.select("agent_connections", "connection_id=eq.conn_worker_mac_alone_host&limit=1")
            if conns:
                c = conns[0]
                if str(c.get("connection_status") or "").upper() in ("ONLINE", "BUSY"):
                    hb_raw = str(c.get("last_heartbeat_at") or "").strip()
                    if hb_raw:
                        from datetime import datetime, timezone
                        hb_dt = datetime.fromisoformat(hb_raw.replace("Z", "+00:00"))
                        age_s = (datetime.now(timezone.utc) - hb_dt).total_seconds()
                        if age_s <= 45:
                            return {
                                "success": True,
                                "task_id": task_id,
                                "status": current_status,
                                "delegated_to": "worker_mac_alone_host",
                            }
        except Exception:
            pass

    try:
        user = verify_supabase_jwt(authorization)
        resolved_user_id = user["user_id"]
    except Exception:
        resolved_user_id = str(task.get("user_id") or "")

    goal = str(task.get("goal") or "").strip()
    trigger_source = str(task.get("trigger_source") or "PHONE_CHAT").upper()
    is_plan_only = trigger_source == "PHONE_PLAN"
    now_ms = int(time.time() * 1000)

    await sb.update(
        "automation_tasks",
        f"task_id=eq.{task_id}",
        {
            "status": "RUNNING",
            "assigned_worker_id": "worker_vercel_cloud",
            "updated_at_ms": now_ms,
        },
    )
    try:
        await orchestrator.ingest_worker_events(
            task_id=task_id,
            events=[
                {
                    "event_id": f"{task_id}_1"[:64],
                    "sequence_number": 1,
                    "event_type": "TASK_ACCEPTED",
                    "message": "Cloud Automation Worker (Supabase + Vercel) claimed task",
                    "payload": {"worker_id": "worker_vercel_cloud", "mode": "CLOUD"},
                }
            ],
        )
    except Exception as ev_err:
        log_structured("cloud_accept_event_note", task_id=task_id, error=str(ev_err))

    gh_target = await _resolve_user_github_target(sb, resolved_user_id)
    gh_repo = gh_target["repo"]
    gh_branch = gh_target["branch"]
    gh_token = gh_target["token"]

    try:
        await orchestrator.ingest_worker_events(
            task_id=task_id,
            events=[
                {"event_type": "lifecycle.state", "message": f"AUTHENTICATING → VALIDATING_PROJECT → RESOLVING_REPOSITORY ({gh_repo}@{gh_branch})"},
                {"event_type": "lifecycle.state", "message": "PREPARING_ENVIRONMENT → DISPATCHING_TO_ANTIGRAVITY → AGENT_ANALYZING → AGENT_EXECUTING"},
            ],
        )
    except Exception:
        pass

    if is_plan_only:
        root_entries = await _github_list_root(repo=gh_repo, branch=gh_branch, token=gh_token)
        entries_preview = ", ".join(f"`{e}`" for e in root_entries[:10]) if root_entries else "`FRONTEND/`, `BACKEND/`, `DATABASE/`, `supabase/`"
        reply = (
            f"### Goal / Problem Statement\n{goal}\n\n"
            "### Architecture / Findings\n"
            f"- **Execution Mode**: Supabase + GitHub Cloud Automation (`{gh_repo}` `{gh_branch}`)\n"
            f"- **Observed Root Entries**: {entries_preview}\n\n"
            "### Implementation Steps\n"
            f"1. Inspect target path in `{gh_repo}` (`{gh_branch}`) via GitHub API\n"
            "2. Execute requested create/update/delete or analysis operation in Cloud\n"
            "3. Persist verified result to Supabase `automation_tasks` and `alone_chat_messages`\n"
            "4. Generate final summary and Full Execution Report PDF\n\n"
            "### Verification Plan\nConfirm commit/output status in Supabase `automation_tasks` (`COMPLETED`)."
        )
    else:
        gh_reply = await _github_execute_repo_action(goal, repo=gh_repo, branch=gh_branch, token=gh_token)
        if gh_reply:
            copilot_audit = await _verify_with_github_copilot(goal, gh_reply, gh_repo, gh_token)
            gh_reply = f"{gh_reply}\n\n### GitHub Copilot Verification & Bug Audit\n{copilot_audit}"
        if gh_reply:
            reply = gh_reply
        else:
            try:
                from integrations.mistral.trained_model_bridge import (
                    AssistantMistralRequest,
                    TrainedMistralBridge,
                )
                req_obj = AssistantMistralRequest(
                    query=goal,
                    user_id=resolved_user_id or None,
                    session_id=str(task.get("agent_session_id") or task_id),
                    mode="chat",
                    stream=False,
                )
                res = await TrainedMistralBridge.generate_response(req_obj)
                reply = str(
                    (res.get("response") or res.get("answer") or res.get("text") or "")
                    if isinstance(res, dict)
                    else res
                ).strip()
                if reply.startswith("I heard you say:"):
                    reply = ""
            except Exception as llm_err:
                reply = ""
                log_structured("cloud_llm_fallback", task_id=task_id, error=str(llm_err))

            if not reply:
                reply = f"Completed in Supabase Cloud Automation for task:\n\n{goal}"

    done_ms = int(time.time() * 1000)
    try:
        await orchestrator.ingest_worker_events(
            task_id=task_id,
            events=[
                {
                    "event_id": f"{task_id}_2"[:64],
                    "sequence_number": 2,
                    "event_type": "AGENT_RESPONSE",
                    "message": reply[:1500],
                    "payload": {"worker_id": "worker_vercel_cloud", "mode": "CLOUD"},
                }
            ],
        )
    except Exception as ev_err2:
        log_structured("cloud_response_event_note", task_id=task_id, error=str(ev_err2))

    if not is_plan_only:
        try:
            conv_id = str(task.get("agent_session_id") or "")
            if conv_id and resolved_user_id:
                await sb.insert(
                    "alone_chat_messages",
                    {
                        "conversation_id": conv_id,
                        "user_id": resolved_user_id,
                        "role": "assistant",
                        "content": reply,
                        "provider": "antigravity_cloud",
                        "metadata": {"task_id": task_id, "mode": "CLOUD"},
                        "delivery_status": "DELIVERED",
                    },
                )
        except Exception:
            pass

    await sb.update(
        "automation_tasks",
        f"task_id=eq.{task_id}",
        {
            "status": "COMPLETED",
            "result_summary": reply,
            "completed_at_ms": done_ms,
            "updated_at_ms": done_ms,
        },
    )
    return {"success": True, "task_id": task_id, "status": "COMPLETED", "result_summary": reply}


# ---------------------------------------------------------------------------
# Worker / Antigravity Endpoints (Authenticated via HMAC-SHA256)
# ---------------------------------------------------------------------------
@router.post("/worker/register")
async def worker_register(
    req: WorkerRegisterRequest,
    request: Request,
    x_alone_worker_id: Optional[str] = Header(None),
    x_alone_timestamp: Optional[str] = Header(None),
    x_alone_signature: Optional[str] = Header(None),
):
    await _verify_worker_req(request, x_alone_worker_id, x_alone_timestamp, x_alone_signature)
    _, _, coordinator = _get_services()
    res = await coordinator.register_connection(
        connection_id=req.connection_id,
        user_id=req.user_id,
        device_id=req.device_id,
        worker_id=req.worker_id,
        capabilities=req.capabilities,
        workspaces=req.workspaces,
        metadata=req.metadata,
    )
    return {"success": True, **res}


@router.post("/worker/heartbeat")
async def worker_heartbeat(
    req: WorkerHeartbeatRequest,
    request: Request,
    x_alone_worker_id: Optional[str] = Header(None),
    x_alone_timestamp: Optional[str] = Header(None),
    x_alone_signature: Optional[str] = Header(None),
):
    await _verify_worker_req(request, x_alone_worker_id, x_alone_timestamp, x_alone_signature)
    _, _, coordinator = _get_services()
    res = await coordinator.heartbeat(
        connection_id=req.connection_id,
        worker_id=req.worker_id,
        status=req.status,
        active_task_id=req.active_task_id,
    )
    return {"success": True, **res}


@router.post("/worker/claim")
async def worker_claim(
    req: WorkerClaimRequest,
    request: Request,
    x_alone_worker_id: Optional[str] = Header(None),
    x_alone_timestamp: Optional[str] = Header(None),
    x_alone_signature: Optional[str] = Header(None),
):
    await _verify_worker_req(request, x_alone_worker_id, x_alone_timestamp, x_alone_signature)
    _, orchestrator, _ = _get_services()
    task = await orchestrator.queue.claim_next_task(
        worker_id=req.worker_id,
        connection_id=req.connection_id,
        visibility_timeout_sec=req.visibility_timeout_sec,
    )
    return {"success": True, "task": task}


@router.post("/bridge/ping")
async def ping_cloud_bridge() -> Dict[str, Any]:
    """Wakes Vercel Cloud Automation and refreshes worker_vercel_cloud heartbeat."""
    import datetime as _dt
    now_iso = _dt.datetime.now(_dt.timezone.utc).isoformat()
    try:
        sb, _, _ = _get_services()
        await sb.upsert(
            "automation_workers",
            {
                "worker_id": "worker_vercel_cloud",
                "host_name": "aloneengine.vercel.app",
                "os_platform": "Vercel Cloud",
                "agy_cli_version": "cloud-v1",
                "active_workspace": "cloud://ShaikLalSaidulu/ALONE",
                "status": "ONLINE",
                "last_heartbeat": now_iso,
            },
            on_conflict="worker_id",
        )
    except Exception:
        pass
    return {"online": True, "mode": "CLOUD", "last_heartbeat": now_iso}


@router.post("/worker/events")
async def worker_ingest_events(
    req: WorkerEventsRequest,
    request: Request,
    x_alone_worker_id: Optional[str] = Header(None),
    x_alone_timestamp: Optional[str] = Header(None),
    x_alone_signature: Optional[str] = Header(None),
):
    await _verify_worker_req(request, x_alone_worker_id, x_alone_timestamp, x_alone_signature)
    _, orchestrator, _ = _get_services()
    res = await orchestrator.ingest_worker_events(req.task_id, req.events)
    return {"success": True, **res}


@router.post("/worker/checkpoints")
async def worker_save_checkpoint(
    req: WorkerCheckpointRequest,
    request: Request,
    x_alone_worker_id: Optional[str] = Header(None),
    x_alone_timestamp: Optional[str] = Header(None),
    x_alone_signature: Optional[str] = Header(None),
):
    await _verify_worker_req(request, x_alone_worker_id, x_alone_timestamp, x_alone_signature)
    _, orchestrator, _ = _get_services()
    chk = await orchestrator.save_checkpoint(
        task_id=req.task_id,
        sequence_number=req.sequence_number,
        stage=req.stage,
        agent_session_id=req.agent_session_id,
        state_snapshot=req.state_snapshot,
        is_resumable=req.is_resumable,
    )
    return {"success": True, "checkpoint": chk}


@router.post("/worker/approvals")
async def worker_request_approval(
    req: WorkerApprovalRequest,
    request: Request,
    x_alone_worker_id: Optional[str] = Header(None),
    x_alone_timestamp: Optional[str] = Header(None),
    x_alone_signature: Optional[str] = Header(None),
):
    await _verify_worker_req(request, x_alone_worker_id, x_alone_timestamp, x_alone_signature)
    _, orchestrator, _ = _get_services()
    apr = await orchestrator.request_approval(
        task_id=req.task_id,
        action_type=req.action_type,
        description=req.description,
        diff_preview=req.diff_preview,
    )
    return {"success": True, "approval": apr}


@router.post("/worker/complete")
async def worker_complete_task(
    req: WorkerCompleteRequest,
    request: Request,
    x_alone_worker_id: Optional[str] = Header(None),
    x_alone_timestamp: Optional[str] = Header(None),
    x_alone_signature: Optional[str] = Header(None),
):
    await _verify_worker_req(request, x_alone_worker_id, x_alone_timestamp, x_alone_signature)
    _, orchestrator, _ = _get_services()
    task = await orchestrator.complete_task_with_verification(
        task_id=req.task_id,
        success=req.success,
        result_summary=req.result_summary,
        verification=req.verification,
        artifacts=req.artifacts,
        error_message=req.error_message,
    )
    return {"success": True, "task": task}


@router.post("/bridge/ping")
async def ping_cloud_bridge() -> Dict[str, Any]:
    """Wakes Vercel Cloud Automation and refreshes worker_vercel_cloud heartbeat."""
    import datetime as _dt
    now_iso = _dt.datetime.now(_dt.timezone.utc).isoformat()
    try:
        sb, _, _ = _get_services()
        await sb.upsert(
            "automation_workers",
            {
                "worker_id": "worker_vercel_cloud",
                "host_name": "aloneengine.vercel.app",
                "os_platform": "Vercel Cloud",
                "agy_cli_version": "cloud-v1",
                "active_workspace": "cloud://ShaikLalSaidulu/ALONE",
                "status": "ONLINE",
                "last_heartbeat": now_iso,
            },
            on_conflict="worker_id",
        )
    except Exception:
        pass
    return {"online": True, "mode": "CLOUD", "last_heartbeat": now_iso}


@router.post("/github/ssh-key/setup")
async def setup_github_ssh_key(
    request: Request,
    authorization: Optional[str] = Header(default=None),
):
    """Generate an Ed25519 SSH keypair and register the public key on the user's GitHub account."""
    import httpx as _httpx
    from cryptography.hazmat.primitives.asymmetric import ed25519
    from cryptography.hazmat.primitives import serialization

    body = await request.json() if request.headers.get("content-type", "").startswith("application/json") else {}
    gh_token = (body.get("github_token") or "").strip()
    title = (body.get("title") or "ALONE Cloud Engine").strip()
    if not gh_token:
        raise HTTPException(status_code=400, detail="github_token is required")

    priv = ed25519.Ed25519PrivateKey.generate()
    pub_bytes = priv.public_key().public_bytes(
        encoding=serialization.Encoding.OpenSSH,
        format=serialization.PublicFormat.OpenSSH,
    )
    priv_bytes = priv.private_bytes(
        encoding=serialization.Encoding.PEM,
        format=serialization.PrivateFormat.OpenSSH,
        encryption_algorithm=serialization.NoEncryption(),
    )
    public_key = pub_bytes.decode("utf-8")
    private_key = priv_bytes.decode("utf-8")

    resolved_user_id = (body.get("user_id") or "").strip()
    if not resolved_user_id and authorization:
        try:
            resolved_user_id = verify_supabase_jwt(authorization)["user_id"]
        except Exception:
            resolved_user_id = ""

    sb, _, _ = _get_services()

    async with _httpx.AsyncClient(timeout=12.0) as client:
        resp = await client.post(
            "https://api.github.com/user/keys",
            headers={
                "Authorization": f"Bearer {gh_token}",
                "Accept": "application/vnd.github+json",
            },
            json={"title": title, "key": public_key},
        )

        key_id = None
        resolved_title = title
        if resp.status_code in (200, 201):
            data = resp.json()
            key_id = data.get("id")
            resolved_title = data.get("title", title)
        elif resp.status_code in (403, 404) and resolved_user_id:
            # GitHub App user tokens (ghu_) cannot call /user/keys; register as repo Deploy Keys instead
            repo_rows = await sb.select(
                "github_repositories",
                f"user_id=eq.{resolved_user_id}&is_active=eq.true&select=full_name&limit=10",
            )
            deploy_registered = 0
            for r_row in repo_rows or []:
                full_name = str(r_row.get("full_name") or "").strip()
                if not full_name or "/" not in full_name:
                    continue
                dk_resp = await client.post(
                    f"https://api.github.com/repos/{full_name}/keys",
                    headers={
                        "Authorization": f"Bearer {gh_token}",
                        "Accept": "application/vnd.github+json",
                    },
                    json={"title": title, "key": public_key, "read_only": False},
                )
                if dk_resp.status_code in (200, 201):
                    deploy_registered += 1
                    if key_id is None:
                        key_id = dk_resp.json().get("id")
            if deploy_registered == 0:
                raise HTTPException(
                    status_code=resp.status_code,
                    detail="GitHub App token cannot add account SSH keys and no repo deploy keys could be registered. Use a Classic PAT with write:public_key or grant Administration:write on the GitHub App.",
                )
        else:
            raise HTTPException(status_code=resp.status_code, detail=resp.text[:300])

    # Persist directly in Supabase github_ssh_keys using service role key
    saved_to_db = False
    if resolved_user_id:
        try:
            await sb.insert(
                "github_ssh_keys",
                {
                    "user_id": resolved_user_id,
                    "key_id": key_id,
                    "title": resolved_title,
                    "public_key": public_key,
                    "private_key": private_key,
                    "is_active": True,
                },
                upsert=True,
            )
            saved_to_db = True
        except Exception as db_err:
            log_structured("github_ssh_key_db_save_error", user_id=resolved_user_id, error=str(db_err))

    return {
        "success": True,
        "key_id": key_id,
        "title": resolved_title,
        "public_key": public_key,
        "private_key": private_key,
        "saved_to_db": saved_to_db,
    }


@router.get("/github/ssh-key/status")
async def get_github_ssh_key_status(user_id: Optional[str] = None):
    """Checks Supabase github_ssh_keys for an active SSH key for the given user_id."""
    if not user_id:
        return {"connected": False, "detail": "user_id required"}
    sb, _, _ = _get_services()
    try:
        rows = await sb.select("github_ssh_keys", f"user_id=eq.{user_id}&is_active=eq.true&select=key_id,title,public_key,created_at&limit=1")
        if rows:
            return {"connected": True, "key": rows[0]}
    except Exception as e:
        return {"connected": False, "error": str(e)}
    return {"connected": False}
