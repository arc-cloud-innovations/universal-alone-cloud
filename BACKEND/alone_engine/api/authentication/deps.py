"""
ALONE FastAPI Authentication Dependencies.
"""

from typing import Optional, Dict, Any
from fastapi import Header, HTTPException, status
from alone_engine.security.jwt_verifier import SupabaseJWTVerifier
from alone_engine.security.token_validation import (
    SecurityError,
    InvalidTokenError,
    ExpiredTokenError,
    MissingAuthHeaderError,
)

def get_current_user(authorization: Optional[str] = Header(None)) -> Dict[str, Any]:
    """
    FastAPI dependency enforcing valid Supabase JWT authentication.
    Returns verified user claims or raises HTTP 401 Unauthorized.
    """
    if not authorization:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Authorization header is missing",
            headers={"WWW-Authenticate": "Bearer"},
        )

    parts = authorization.split(" ", 1)
    if len(parts) != 2 or parts[0].lower() != "bearer":
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Invalid Authorization scheme: Bearer <token> required",
            headers={"WWW-Authenticate": "Bearer"},
        )

    token = parts[1].strip()
    try:
        return SupabaseJWTVerifier.verify_token(token)
    except ExpiredTokenError as e:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail=f"Token expired: {str(e)}",
            headers={"WWW-Authenticate": "Bearer error=\"invalid_token\", error_description=\"token expired\""},
        )
    except (InvalidTokenError, SecurityError) as e:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail=f"Authentication failed: {str(e)}",
            headers={"WWW-Authenticate": "Bearer error=\"invalid_token\""},
        )

def get_optional_user(authorization: Optional[str] = Header(None)) -> Optional[Dict[str, Any]]:
    """
    FastAPI dependency for optional authentication.
    Returns user dict if valid Bearer token provided, None if no header,
    or raises HTTP 401 if a token was supplied but is invalid/expired.
    """
    if not authorization:
        return None
    return get_current_user(authorization)
