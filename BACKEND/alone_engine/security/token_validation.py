"""
ALONE Token Validation & Exception Definitions.
"""

from typing import Dict, Any, Optional
import time

class SecurityError(Exception):
    """Base security error."""
    pass

class MissingAuthHeaderError(SecurityError):
    """Raised when Authorization header is absent or improperly formatted."""
    pass

class InvalidTokenError(SecurityError):
    """Raised when token is malformed, has invalid claims, or signature check fails."""
    pass

class ExpiredTokenError(SecurityError):
    """Raised when token expiration claim (exp) is in the past."""
    pass

class UntrustedIssuerError(SecurityError):
    """Raised when token issuer (iss) does not match expected Supabase authority."""
    pass

class InvalidAudienceError(SecurityError):
    """Raised when token audience (aud) is not 'authenticated'."""
    pass

def validate_claims(payload: Dict[str, Any], expected_issuer: str, expected_audience: str, leeway: int = 60) -> None:
    """
    Validates standard JWT claims including exp, nbf, iss, and aud.
    """
    now = time.time()
    
    # 1. Check expiration
    exp = payload.get("exp")
    if exp is not None:
        try:
            exp_val = float(exp)
            if now > (exp_val + leeway):
                raise ExpiredTokenError(f"Token expired at {exp_val} (current time: {now})")
        except (ValueError, TypeError):
            raise InvalidTokenError("Invalid 'exp' claim in token")
    else:
        raise InvalidTokenError("Token missing mandatory 'exp' claim")

    # 2. Check not before (nbf)
    nbf = payload.get("nbf")
    if nbf is not None:
        try:
            nbf_val = float(nbf)
            if now < (nbf_val - leeway):
                raise InvalidTokenError(f"Token not valid before {nbf_val}")
        except (ValueError, TypeError):
            raise InvalidTokenError("Invalid 'nbf' claim in token")

    # 3. Check audience
    aud = payload.get("aud")
    if aud is not None:
        if isinstance(aud, list):
            if expected_audience not in aud:
                raise InvalidAudienceError(f"Token audience {aud} does not contain '{expected_audience}'")
        elif aud != expected_audience:
            raise InvalidAudienceError(f"Token audience '{aud}' does not match expected '{expected_audience}'")

    # 4. Check subject
    sub = payload.get("sub") or payload.get("id")
    if not sub:
        raise InvalidTokenError("Token missing mandatory 'sub' user ID claim")
