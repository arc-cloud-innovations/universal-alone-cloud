"""
Stone 4.0 - App Detector
========================
Resolves Android package names to human-friendly application names and categories.
"""

from typing import Optional, Dict

COMMON_PACKAGES: Dict[str, str] = {
    "com.google.android.youtube": "YouTube",
    "com.android.settings": "Settings",
    "com.google.android.apps.chrome": "Google Chrome",
    "com.android.chrome": "Google Chrome",
    "com.google.android.apps.messaging": "Messages",
    "com.whatsapp": "WhatsApp",
    "com.instagram.android": "Instagram",
    "com.google.android.gm": "Gmail",
    "com.google.android.apps.maps": "Google Maps",
    "com.google.android.apps.photos": "Google Photos",
    "com.android.calculator2": "Calculator",
    "com.sec.android.app.popupcalculator": "Calculator",
    "com.spotify.music": "Spotify",
    "com.netflix.mediaclient": "Netflix",
    "com.twitter.android": "Twitter / X",
    "com.alone": "ALONE",
    "com.alone.assistant": "ALONE",
}


class AppDetector:
    """Detects and resolves app identity."""

    @classmethod
    def resolve_app_name(cls, package_name: Optional[str], provided_app_name: Optional[str] = None) -> str:
        """Returns the best human-readable app name from package or hints."""
        if provided_app_name and provided_app_name.strip():
            return provided_app_name.strip()

        if not package_name:
            return "Unknown App"

        pkg_clean = package_name.strip().lower()
        if pkg_clean in COMMON_PACKAGES:
            return COMMON_PACKAGES[pkg_clean]

        # Heuristic fallback: e.g. "com.example.fooddelivery" -> "Fooddelivery"
        parts = package_name.split(".")
        if len(parts) >= 2:
            candidate = parts[-1]
            if candidate.lower() in ["android", "app", "mobile"] and len(parts) >= 3:
                candidate = parts[-2]
            return candidate.replace("_", " ").title()

        return package_name
