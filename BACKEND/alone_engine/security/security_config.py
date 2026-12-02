"""
ALONE Security Configuration for Supabase Authentication and Cryptographic Verification.
"""

import os
from typing import Optional, List
from pydantic import BaseModel

class SecuritySettings(BaseModel):
    supabase_url: str = os.getenv("SUPABASE_URL", "https://rikhxcqwtnljurvrulyv.supabase.co").rstrip("/")
    supabase_anon_key: str = os.getenv("SUPABASE_ANON_KEY", "sb_publishable_sGfli4SsYMGo7CdbSe74kg_wP18647Z")
    supabase_jwt_secret: Optional[str] = os.getenv("SUPABASE_JWT_SECRET", None)
    
    # Expected JWT Claims
    expected_issuer: str = os.getenv("SUPABASE_ISSUER", f"{os.getenv('SUPABASE_URL', 'https://rikhxcqwtnljurvrulyv.supabase.co').rstrip('/')}/auth/v1")
    expected_audience: str = os.getenv("SUPABASE_AUDIENCE", "authenticated")
    allowed_algorithms: List[str] = ["ES256", "RS256", "HS256"]
    
    # Endpoints
    jwks_url: str = f"{os.getenv('SUPABASE_URL', 'https://rikhxcqwtnljurvrulyv.supabase.co').rstrip('/')}/auth/v1/.well-known/jwks.json"
    user_url: str = f"{os.getenv('SUPABASE_URL', 'https://rikhxcqwtnljurvrulyv.supabase.co').rstrip('/')}/auth/v1/user"
    
    # Time tolerances
    clock_skew_seconds: int = 60
    cache_ttl_seconds: int = 3600

security_settings = SecuritySettings()
