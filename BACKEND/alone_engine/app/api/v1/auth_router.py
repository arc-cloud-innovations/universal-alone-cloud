"""
ALONE — Enterprise Zero-Trust Authentication Router (v1)
Provides device attestation, JWT issuance, token verification, and cryptographically verified commands.
"""

import time
import secrets
from typing import Optional, Dict, Any
from fastapi import APIRouter, HTTPException, Header, Body
from pydantic import BaseModel, Field
from app.security.crypto_verifier import crypto_verifier
from app.security.jwt_auth import jwt_manager
from app.security.action_policy import ActionPolicy, RiskLevel
from app.utils.logger import get_logger

logger = get_logger("api.v1.auth")

router = APIRouter(prefix="/api/v1/auth", tags=["Authentication & Zero-Trust"])

# Registered devices store: device_id -> {"secret": str, "public_key": str, "name": str}
_DEVICE_REGISTRY: Dict[str, Dict[str, Any]] = {
    "default-android-device": {
        "secret": "alone-default-dev-secret-key-32b",
        "public_key": "",
        "name": "Default Android Device",
        "enrolled_at": time.time()
    }
}


class DeviceEnrollRequest(BaseModel):
    device_id: str = Field(..., description="Unique hardware UUID or Android ID")
    device_name: str = Field(..., description="Human-readable device model name")
    public_key_b64: Optional[str] = Field(None, description="ECDSA P-256 Public Key Certificate from Android KeyStore")


class DeviceEnrollResponse(BaseModel):
    device_id: str
    client_secret: str
    status: str
    issued_at: float


class TokenRequest(BaseModel):
    device_id: str
    client_secret: str
    scopes: Optional[list] = ["assistant:command", "assistant:read"]


class TokenResponse(BaseModel):
    access_token: str
    token_type: str = "Bearer"
    expires_in: int
    device_id: str


class SecureCommandRequest(BaseModel):
    command: str
    device_id: str
    payload_json: Optional[str] = None


@router.post("/enroll", response_model=DeviceEnrollResponse)
def enroll_device(request: DeviceEnrollRequest):
    """Enrolls a new client device and provisions a shared secret for HMAC-SHA256 signing."""
    new_secret = secrets.token_hex(32)
    _DEVICE_REGISTRY[request.device_id] = {
        "secret": new_secret,
        "public_key": request.public_key_b64 or "",
        "name": request.device_name,
        "enrolled_at": time.time()
    }
    logger.info(f"Enrolled new device {request.device_id} ({request.device_name})")
    return DeviceEnrollResponse(
        device_id=request.device_id,
        client_secret=new_secret,
        status="ENROLLED",
        issued_at=time.time()
    )


@router.post("/token", response_model=TokenResponse)
def issue_token(request: TokenRequest):
    """Issues a short-lived JWT token for an enrolled device."""
    device = _DEVICE_REGISTRY.get(request.device_id)
    if not device or device["secret"] != request.client_secret:
        raise HTTPException(status_code=401, detail="Invalid device_id or client_secret.")

    expires_in = 3600  # 1 hour
    token = jwt_manager.create_token(
        subject=request.device_id,
        scopes=request.scopes,
        custom_claims={"device_name": device["name"]},
        expires_in=expires_in
    )
    return TokenResponse(
        access_token=token,
        token_type="Bearer",
        expires_in=expires_in,
        device_id=request.device_id
    )


@router.get("/verify")
def verify_token(authorization: Optional[str] = Header(None)):
    """Verifies a Bearer JWT token."""
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(status_code=401, detail="Missing or invalid Authorization header.")

    token = authorization[7:].strip()
    is_valid, payload, reason = jwt_manager.decode_and_verify(token)
    if not is_valid:
        raise HTTPException(status_code=401, detail=f"Token verification failed: {reason}")

    return {
        "valid": True,
        "claims": payload
    }


@router.post("/verify-command")
def verify_signed_command(
    request: SecureCommandRequest,
    x_alone_timestamp: int = Header(..., description="Timestamp in milliseconds"),
    x_alone_nonce: str = Header(..., description="Unique cryptographic nonce"),
    x_alone_signature: str = Header(..., description="Base64 HMAC-SHA256 signature")
):
    """
    Zero-Trust endpoint that verifies cryptographic request integrity, anti-replay nonce,
    and timestamp freshness before executing any command.
    """
    device = _DEVICE_REGISTRY.get(request.device_id)
    secret = device["secret"] if device else "alone-default-dev-secret-key-32b"

    payload_to_verify = request.payload_json or request.command
    is_valid, reason = crypto_verifier.verify_request(
        payload=payload_to_verify,
        timestamp_ms=x_alone_timestamp,
        nonce=x_alone_nonce,
        signature_b64=x_alone_signature,
        custom_secret=secret
    )

    if not is_valid:
        logger.warning(f"Rejected unverified command from {request.device_id}: {reason}")
        raise HTTPException(status_code=403, detail=f"Zero-Trust signature verification failed: {reason}")

    return {
        "verified": True,
        "device_id": request.device_id,
        "command": request.command,
        "timestamp": x_alone_timestamp,
        "status": "ACCEPTED"
    }
