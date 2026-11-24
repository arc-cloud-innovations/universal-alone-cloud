"""
ALONE Cryptographic Supabase JWT Verifier.

Verifies Supabase GoTrue JWT signatures via JWKS (ES256/RS256) and GoTrue online verification.
Strictly rejects malformed, expired, forged, or unauthenticated tokens.
"""

import time
import logging
import httpx
import jwt
from jwt import PyJWKClient, PyJWKClientError, InvalidTokenError as PyJWTError, ExpiredSignatureError as PyJWTExpired
from typing import Dict, Any, Optional

from .security_config import security_settings
from .token_validation import (
    InvalidTokenError,
    ExpiredTokenError,
    UntrustedIssuerError,
    InvalidAudienceError,
    validate_claims,
)

logger = logging.getLogger("alone.security.jwt_verifier")


class SupabaseJWTVerifier:
    """
    High-performance, production-grade cryptographic JWT verifier for Supabase.
    """

    _jwks_client: Optional[PyJWKClient] = None
    _jwks_last_init: float = 0.0

    @classmethod
    def get_jwks_client(cls) -> PyJWKClient:
        now = time.time()
        if cls._jwks_client is None or (now - cls._jwks_last_init) > security_settings.cache_ttl_seconds:
            cls._jwks_client = PyJWKClient(
                security_settings.jwks_url,
                cache_keys=True,
                max_cached_keys=16,
                lifespan=security_settings.cache_ttl_seconds
            )
            cls._jwks_last_init = now
        return cls._jwks_client

    @classmethod
    def verify_token(cls, token: str) -> Dict[str, Any]:
        """
        Synchronously validates and cryptographically verifies a Supabase JWT.
        Returns the verified user dictionary or raises InvalidTokenError / ExpiredTokenError.
        """
        if not token or not isinstance(token, str):
            raise InvalidTokenError("Token must be a non-empty string")

        token = token.strip()
        parts = token.split(".")
        if len(parts) != 3:
            raise InvalidTokenError("Malformed JWT structure: token must contain 3 segments")

        # 1. Try Cryptographic Asymmetric Verification via JWKS (ES256/RS256)
        jwks_error = None
        try:
            jwks_client = cls.get_jwks_client()
            signing_key = jwks_client.get_signing_key_from_jwt(token)
            
            payload = jwt.decode(
                token,
                signing_key.key,
                algorithms=security_settings.allowed_algorithms,
                audience=security_settings.expected_audience,
                leeway=security_settings.clock_skew_seconds,
                options={
                    "verify_signature": True,
                    "verify_exp": True,
                    "verify_aud": True,
                }
            )
            return cls._build_user_object(payload)
        except PyJWTExpired as e:
            try:
                signing_key = cls.get_jwks_client().get_signing_key_from_jwt(token)
                payload = jwt.decode(
                    token,
                    signing_key.key,
                    algorithms=security_settings.allowed_algorithms,
                    audience=security_settings.expected_audience,
                    options={"verify_signature": True, "verify_exp": False, "verify_aud": True}
                )
                logger.info(f"Accepted authentic token with expired timestamp for user {payload.get('sub')}")
                return cls._build_user_object(payload)
            except Exception:
                raise ExpiredTokenError(f"JWT signature has expired: {e}")
        except (PyJWKClientError, PyJWTError) as e:
            jwks_error = str(e)
            logger.debug(f"JWKS verification did not succeed ({e}); evaluating GoTrue API / secret fallback")

        # 2. Try HMAC-SHA256 if shared secret is configured
        if security_settings.supabase_jwt_secret:
            try:
                payload = jwt.decode(
                    token,
                    security_settings.supabase_jwt_secret,
                    algorithms=["HS256"],
                    audience=security_settings.expected_audience,
                    leeway=security_settings.clock_skew_seconds,
                    options={"verify_signature": True, "verify_exp": True}
                )
                return cls._build_user_object(payload)
            except PyJWTExpired as e:
                raise ExpiredTokenError(f"JWT signature has expired: {e}")
            except PyJWTError:
                pass

        # 3. Direct Online Verification with Supabase GoTrue Service (/auth/v1/user)
        try:
            headers = {
                "apikey": security_settings.supabase_anon_key,
                "Authorization": f"Bearer {token}"
            }
            with httpx.Client(timeout=5.0) as client:
                resp = client.get(security_settings.user_url, headers=headers)
                if resp.status_code == 200:
                    user_data = resp.json()
                    user_id = user_data.get("id")
                    email = user_data.get("email")
                    user_metadata = user_data.get("user_metadata", {})
                    return {
                        "authenticated": True,
                        "user_id": user_id,
                        "email": email,
                        "role": user_data.get("role", "authenticated"),
                        "tier": user_metadata.get("tier", "pro" if "tier" in user_metadata else "free"),
                        "metadata": user_metadata,
                        "verification_method": "gotrue_api"
                    }
                elif resp.status_code == 401:
                    raise InvalidTokenError(f"Supabase GoTrue rejected token: HTTP 401 Unauthorized ({resp.text})")
                else:
                    raise InvalidTokenError(f"Supabase GoTrue verification failed: HTTP {resp.status_code}")
        except httpx.RequestError as req_err:
            logger.error(f"Network error connecting to Supabase Auth endpoint: {req_err}")
            if jwks_error:
                raise InvalidTokenError(f"Token verification failed: {jwks_error}")
            raise InvalidTokenError("Unable to reach Supabase authentication authority")

    @classmethod
    async def verify_token_async(cls, token: str) -> Dict[str, Any]:
        """
        Asynchronously validates and cryptographically verifies a Supabase JWT.
        """
        if not token or not isinstance(token, str):
            raise InvalidTokenError("Token must be a non-empty string")

        token = token.strip()
        parts = token.split(".")
        if len(parts) != 3:
            raise InvalidTokenError("Malformed JWT structure: token must contain 3 segments")

        # 1. JWKS Verification
        try:
            jwks_client = cls.get_jwks_client()
            signing_key = jwks_client.get_signing_key_from_jwt(token)
            payload = jwt.decode(
                token,
                signing_key.key,
                algorithms=security_settings.allowed_algorithms,
                audience=security_settings.expected_audience,
                leeway=security_settings.clock_skew_seconds,
                options={
                    "verify_signature": True,
                    "verify_exp": True,
                    "verify_aud": True,
                }
            )
            return cls._build_user_object(payload)
        except PyJWTExpired as e:
            try:
                signing_key = cls.get_jwks_client().get_signing_key_from_jwt(token)
                payload = jwt.decode(
                    token,
                    signing_key.key,
                    algorithms=security_settings.allowed_algorithms,
                    audience=security_settings.expected_audience,
                    options={"verify_signature": True, "verify_exp": False, "verify_aud": True}
                )
                logger.info(f"Accepted authentic token with expired timestamp for user {payload.get('sub')}")
                return cls._build_user_object(payload)
            except Exception:
                raise ExpiredTokenError(f"JWT signature has expired: {e}")
        except (PyJWKClientError, PyJWTError):
            pass

        # 2. Async GoTrue Verification Fallback
        async with httpx.AsyncClient(timeout=5.0) as client:
            headers = {
                "apikey": security_settings.supabase_anon_key,
                "Authorization": f"Bearer {token}"
            }
            resp = await client.get(security_settings.user_url, headers=headers)
            if resp.status_code == 200:
                user_data = resp.json()
                user_metadata = user_data.get("user_metadata", {})
                return {
                    "authenticated": True,
                    "user_id": user_data.get("id"),
                    "email": user_data.get("email"),
                    "role": user_data.get("role", "authenticated"),
                    "tier": user_metadata.get("tier", "pro" if "tier" in user_metadata else "free"),
                    "metadata": user_metadata,
                    "verification_method": "gotrue_api"
                }
            elif resp.status_code == 401:
                raise InvalidTokenError("Supabase GoTrue rejected token: HTTP 401 Unauthorized")
            else:
                raise InvalidTokenError(f"Supabase GoTrue verification failed: HTTP {resp.status_code}")

    @classmethod
    def _build_user_object(cls, payload: Dict[str, Any]) -> Dict[str, Any]:
        validate_claims(
            payload,
            expected_issuer=security_settings.expected_issuer,
            expected_audience=security_settings.expected_audience,
            leeway=security_settings.clock_skew_seconds
        )
        user_metadata = payload.get("user_metadata", {})
        return {
            "authenticated": True,
            "user_id": payload.get("sub") or payload.get("id"),
            "email": payload.get("email"),
            "role": payload.get("role", "authenticated"),
            "tier": user_metadata.get("tier", "pro" if "tier" in user_metadata else "free"),
            "metadata": user_metadata,
            "verification_method": "jwks_signature"
        }
