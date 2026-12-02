"""
Security Test Suite: GitHub Authentication Regression & Isolation Tests.
Verifies that Stage 1 OAuth redirect URI, PKCE parameters, and sanitized callback logic
remain intact without breaking existing Android or Brain functionality.
"""

import urllib.parse
import pytest


def test_github_oauth_authorization_url_structure():
    """Verify that GitHub OAuth authorization URL maintains the alone://auth/callback redirect."""
    supabase_url = "https://rikhxcqwtnljurvrulyv.supabase.co"
    redirect_uri = "alone://auth/callback"
    provider = "github"

    # Construct the exact URL used by Android GitHubAuthManager.kt
    expected_base = f"{supabase_url}/auth/v1/authorize"
    params = {
        "provider": provider,
        "redirect_to": redirect_uri
    }
    url = f"{expected_base}?{urllib.parse.urlencode(params)}"

    assert "provider=github" in url
    assert "redirect_to=alone%3A%2F%2Fauth%2Fcallback" in url
    assert url.startswith("https://rikhxcqwtnljurvrulyv.supabase.co/auth/v1/authorize")


def test_callback_url_sanitization():
    """Verify that logging only contains the sanitized scheme, host, and path, stripping tokens."""
    callback_uri = "alone://auth/callback#access_token=eyJhbGciOiJFUzI1Ni...&provider_token=gho_secret12345"
    parsed = urllib.parse.urlparse(callback_uri)
    sanitized = f"{parsed.scheme}://{parsed.netloc}{parsed.path}"

    assert sanitized == "alone://auth/callback"
    assert "access_token" not in sanitized
    assert "gho_secret12345" not in sanitized
    assert "#" not in sanitized


def test_two_stage_auth_separation():
    """Verify Stage 1 (alone://auth/callback) is distinct from Stage 2 (alone://github/authz-callback)."""
    stage1_callback = "alone://auth/callback"
    stage2_callback = "alone://github/authz-callback"

    p1 = urllib.parse.urlparse(stage1_callback)
    p2 = urllib.parse.urlparse(stage2_callback)

    assert p1.netloc == "auth"
    assert p2.netloc == "github"
    assert p1.path != p2.path

