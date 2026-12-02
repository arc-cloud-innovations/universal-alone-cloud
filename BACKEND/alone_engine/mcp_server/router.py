"""ALONE Remote MCP Server Router (Streamable HTTP POST /mcp + OAuth 2.0 PKCE Discovery)."""

import json
import urllib.parse
from typing import Any, Dict, Optional
from fastapi import APIRouter, Header, HTTPException, Request
from fastapi.responses import JSONResponse

from cloud.supabase_client import SupabaseServiceClient
from orchestration.task_orchestrator import CloudTaskOrchestrator
from mcp_server.auth import (
    ALL_MCP_SCOPES,
    exchange_pkce_code,
    extract_mcp_auth,
    issue_pkce_code,
)
from mcp_server.tools import MCP_TOOLS_CATALOG, execute_mcp_tool
from security.device_auth import verify_supabase_jwt

router = APIRouter(tags=["ALONE Remote MCP"])


def _get_mcp_services():
    db = SupabaseServiceClient()
    return db, CloudTaskOrchestrator(db)


# ---------------------------------------------------------------------------
# OAuth 2.0 Discovery & PKCE Endpoints for Antigravity Remote MCP
# ---------------------------------------------------------------------------
@router.get("/.well-known/oauth-protected-resource")
async def oauth_protected_resource(request: Request):
    base = str(request.base_url).rstrip("/")
    return {
        "resource": f"{base}/mcp",
        "authorization_servers": [base],
        "scopes_supported": ALL_MCP_SCOPES,
        "bearer_methods_supported": ["header"],
    }


@router.get("/.well-known/oauth-authorization-server")
async def oauth_authorization_server(request: Request):
    base = str(request.base_url).rstrip("/")
    return {
        "issuer": base,
        "authorization_endpoint": f"{base}/oauth/authorize",
        "token_endpoint": f"{base}/oauth/token",
        "registration_endpoint": f"{base}/oauth/register",
        "response_types_supported": ["code"],
        "grant_types_supported": ["authorization_code"],
        "code_challenge_methods_supported": ["S256"],
        "scopes_supported": ALL_MCP_SCOPES,
    }


@router.post("/oauth/register")
async def oauth_dynamic_register(request: Request):
    body = await request.json()
    return JSONResponse(
        status_code=201,
        content={
            "client_id": "antigravity-ide-client",
            "client_name": body.get("client_name", "Google Antigravity IDE"),
            "redirect_uris": body.get("redirect_uris", []),
            "token_endpoint_auth_method": "none",
        },
    )


async def _parse_form_or_json(request: Request) -> Dict[str, str]:
    raw = (await request.body()).decode("utf-8", errors="replace")
    ctype = request.headers.get("content-type", "")
    if "application/json" in ctype:
        data = json.loads(raw or "{}")
        return {k: str(v) for k, v in data.items()}
    parsed = urllib.parse.parse_qs(raw, keep_blank_values=True)
    return {k: v[0] for k, v in parsed.items() if v}


@router.post("/oauth/authorize")
async def oauth_authorize(
    request: Request,
    authorization: Optional[str] = Header(None),
):
    user = verify_supabase_jwt(authorization)
    params = await _parse_form_or_json(request)
    code = issue_pkce_code(
        user_id=user["user_id"],
        client_id=params.get("client_id", ""),
        redirect_uri=params.get("redirect_uri", ""),
        code_challenge=params.get("code_challenge", ""),
        scope=params.get("scope", " ".join(ALL_MCP_SCOPES)),
    )
    return {"code": code, "redirect_uri": params.get("redirect_uri", "")}


@router.post("/oauth/token")
async def oauth_token(request: Request):
    params = await _parse_form_or_json(request)
    if params.get("grant_type") != "authorization_code":
        raise HTTPException(status_code=400, detail="Unsupported grant_type")
    return exchange_pkce_code(
        code=params.get("code", ""),
        code_verifier=params.get("code_verifier", ""),
        client_id=params.get("client_id", ""),
    )


# ---------------------------------------------------------------------------
# Streamable HTTP MCP Endpoint (POST /mcp)
# ---------------------------------------------------------------------------
@router.post("/mcp")
async def mcp_streamable_http(
    request: Request,
    authorization: Optional[str] = Header(None),
):
    auth_ctx = extract_mcp_auth(authorization)

    try:
        payload: Dict[str, Any] = await request.json()
    except Exception:
        return JSONResponse(
            status_code=400,
            content={"jsonrpc": "2.0", "id": None, "error": {"code": -32700, "message": "Parse error"}},
        )

    req_id = payload.get("id")
    method = payload.get("method", "")
    params = payload.get("params") or {}

    if method == "initialize":
        return {
            "jsonrpc": "2.0",
            "id": req_id,
            "result": {
                "protocolVersion": "2025-03-26",
                "capabilities": {"tools": {"listChanged": False}},
                "serverInfo": {"name": "alone-assistant-mcp", "version": "2.0.0"},
            },
        }

    if method == "notifications/initialized":
        return JSONResponse(status_code=202, content={"ok": True})

    if method == "ping":
        return {"jsonrpc": "2.0", "id": req_id, "result": {}}

    if method == "tools/list":
        tools = [
            {"name": t["name"], "description": t["description"], "inputSchema": t["inputSchema"]}
            for t in MCP_TOOLS_CATALOG
        ]
        return {"jsonrpc": "2.0", "id": req_id, "result": {"tools": tools}}

    if method == "tools/call":
        tool_name = params.get("name", "")
        arguments = params.get("arguments") or {}
        db, orchestrator = _get_mcp_services()
        try:
            res = await execute_mcp_tool(tool_name, arguments, auth_ctx, db, orchestrator)
            return {
                "jsonrpc": "2.0",
                "id": req_id,
                "result": {
                    "content": [{"type": "text", "text": json.dumps(res, default=str)}],
                    "isError": False,
                },
            }
        except HTTPException as exc:
            return JSONResponse(
                status_code=exc.status_code,
                content={
                    "jsonrpc": "2.0",
                    "id": req_id,
                    "error": {"code": -32001, "message": exc.detail},
                },
            )

    return JSONResponse(
        status_code=400,
        content={"jsonrpc": "2.0", "id": req_id, "error": {"code": -32601, "message": f"Method not found: {method}"}},
    )
