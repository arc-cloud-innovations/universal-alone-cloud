"""ALONE MCP Authentication — OAuth 2.0 PKCE Metadata, Token Validation & Scopes."""

import hashlib
import base64
import os
import time
import uuid
from typing import Any, Dict, List, Optional, Set
from fastapi import HTTPException
from security.device_auth import verify_supabase_jwt

ALL_MCP_SCOPES = [
    "alone.profile.read",
    "alone.memory.read",
    "alone.tasks.read",
    "alone.tasks.write",
    "alone.messages.write",
    "alone.approvals.request",
    "alone.artifacts.write",
    "alone.devices.read",
]

# Short-lived in-memory PKCE auth codes (production deployments can also store in Supabase)
_PKCE_CODES: Dict[str, Dict[str, Any]] = {}
_REVOKED_TOKENS: Set[str] = set()


def revoke_mcp_token(token: str) -> None:
    if token:
        _REVOKED_TOKENS.add(token)


def extract_mcp_auth(authorization: Optional[str]) -> Dict[str, Any]:
    """Validates Bearer token via existing Supabase JWT identity & extracts granted scopes."""
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(
            status_code=401,
            detail="Authentication required",
            headers={"WWW-Authenticate": 'Bearer resource_metadata="/.well-known/oauth-protected-resource"'},
        )
    raw_token = authorization.removeprefix("Bearer ").strip()
    if raw_token in _REVOKED_TOKENS:
        raise HTTPException(status_code=401, detail="Token has been revoked")

    user = verify_supabase_jwt(authorization)

    # Extract scopes from JWT `scope` / `mcp_scopes` claim; default to full user scopes for direct Supabase user JWT
    import jwt as pyjwt
    secret = os.environ.get("SUPABASE_JWT_SECRET", "").strip()
    try:
        if secret:
            claims = pyjwt.decode(raw_token, secret, algorithms=["HS256"], options={"verify_aud": False})
        else:
            claims = pyjwt.decode(raw_token, options={"verify_signature": False})
    except Exception:
        claims = {}

    raw_scopes = claims.get("mcp_scopes") or claims.get("scope")
    if isinstance(raw_scopes, str):
        scopes = set(raw_scopes.split())
    elif isinstance(raw_scopes, list):
        scopes = set(raw_scopes)
    else:
        scopes = set(ALL_MCP_SCOPES)

    return {"user_id": user["user_id"], "email": user.get("email"), "scopes": scopes, "token": raw_token}


def require_scope(auth_ctx: Dict[str, Any], required_scope: str) -> None:
    if required_scope not in auth_ctx.get("scopes", set()):
        raise HTTPException(status_code=403, detail=f"Missing required MCP scope: {required_scope}")


def issue_pkce_code(
    *,
    user_id: str,
    client_id: str,
    redirect_uri: str,
    code_challenge: str,
    scope: str,
) -> str:
    code = f"alone_code_{uuid.uuid4().hex}"
    _PKCE_CODES[code] = {
        "user_id": user_id,
        "client_id": client_id,
        "redirect_uri": redirect_uri,
        "code_challenge": code_challenge,
        "scope": scope or " ".join(ALL_MCP_SCOPES),
        "expires_at": time.time() + 300,
    }
    return code


def exchange_pkce_code(*, code: str, code_verifier: str, client_id: str) -> Dict[str, Any]:
    entry = _PKCE_CODES.pop(code, None)
    if not entry or time.time() > entry["expires_at"]:
        raise HTTPException(status_code=400, detail="Invalid or expired authorization code")
    if entry["client_id"] != client_id:
        raise HTTPException(status_code=400, detail="Client ID mismatch")

    digest = hashlib.sha256(code_verifier.encode("ascii")).digest()
    computed_challenge = base64.urlsafe_b64encode(digest).rstrip(b"=").decode("ascii")
    if computed_challenge != entry["code_challenge"]:
        raise HTTPException(status_code=400, detail="PKCE code_verifier verification failed")

    import jwt as pyjwt
    secret = os.environ.get("SUPABASE_JWT_SECRET", "").strip()
    if not secret:
        raise HTTPException(status_code=500, detail="SUPABASE_JWT_SECRET not configured for token issuance")

    now = int(time.time())
    access_token = pyjwt.encode(
        {
            "sub": entry["user_id"],
            "aud": "alone-mcp",
            "iss": "https://aloneengine.vercel.app",
            "scope": entry["scope"],
            "iat": now,
            "exp": now + 3600,
        },
        secret,
        algorithm="HS256",
    )
    return {
        "access_token": access_token,
        "token_type": "Bearer",
        "expires_in": 3600,
        "scope": entry["scope"],
    }
