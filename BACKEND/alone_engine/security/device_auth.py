"""ALONE Security — Supabase JWT Verification, Device & Workspace Authorization."""

import os
from typing import Any, Dict, Optional
from fastapi import HTTPException
from cloud.supabase_client import SupabaseServiceClient

try:
    import jwt
except ImportError:
    jwt = None


def verify_supabase_jwt(authorization: Optional[str]) -> Dict[str, Any]:
    """Verifies Bearer Supabase JWT. Never trusts unauthenticated or user-supplied user_id."""
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(status_code=401, detail="Missing or invalid Authorization Bearer token")

    token = authorization.removeprefix("Bearer ").strip()
    if not token:
        raise HTTPException(status_code=401, detail="Empty Bearer token")
    if jwt is None:
        raise HTTPException(status_code=500, detail="PyJWT dependency missing on server")

    secret = os.environ.get("SUPABASE_JWT_SECRET", "").strip()
    allow_unverified = os.environ.get("ALONE_ALLOW_DEV_UNVERIFIED_JWT", "0") == "1"

    try:
        if secret:
            payload = jwt.decode(token, secret, algorithms=["HS256"], options={"verify_aud": False})
        elif allow_unverified:
            payload = jwt.decode(token, options={"verify_signature": False})
        else:
            raise HTTPException(status_code=500, detail="SUPABASE_JWT_SECRET not configured")
    except HTTPException:
        raise
    except Exception as exc:
        raise HTTPException(status_code=401, detail=f"Invalid or expired token: {exc}")

    user_id = payload.get("sub") or payload.get("id")
    if not user_id:
        raise HTTPException(status_code=401, detail="Token missing subject (sub)")

    return {"authenticated": True, "user_id": str(user_id), "email": payload.get("email")}


async def assert_device_authorized(db: SupabaseServiceClient, user_id: str, device_id: Optional[str]) -> None:
    """Validates that the device_id belongs to user_id and is authorized in authorized_devices."""
    if not device_id:
        return
    rows = await db.select(
        "authorized_devices",
        f"user_id=eq.{user_id}&device_id=eq.{device_id}&authorization_status=eq.authorized&limit=1",
    )
    if not rows:
        raise HTTPException(status_code=403, detail=f"Device '{device_id}' is not authorized for this user")


async def assert_workspace_authorized(db: SupabaseServiceClient, user_id: str, workspace_id: Optional[str]) -> None:
    """Validates that workspace_id belongs to user_id and is authorized."""
    if not workspace_id or workspace_id == "alone-core":
        return
    rows = await db.select(
        "agent_workspaces",
        f"user_id=eq.{user_id}&workspace_id=eq.{workspace_id}&is_authorized=eq.true&limit=1",
    )
    if not rows:
        raise HTTPException(status_code=403, detail=f"Workspace '{workspace_id}' is not authorized for this user")
