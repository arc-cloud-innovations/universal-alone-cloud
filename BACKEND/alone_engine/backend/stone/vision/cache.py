"""
Stone 4.0 - Screen Cache & Hash Engine
======================================
Implements screen identity hashing and ephemeral caching with TTL (Sections 38, 39, 46).
Prevents stale screen context and redundant analysis while guaranteeing fresh context before actions.
"""

import hashlib
import time
from typing import Optional, Dict, Any, List
from backend.stone.vision.models import ScreenContext, UIElement

DEFAULT_CACHE_TTL_SECONDS = 30.0


class ScreenCacheManager:
    """Manages screen hash calculation and short-lived caching."""

    def __init__(self, ttl_seconds: float = DEFAULT_CACHE_TTL_SECONDS):
        self.ttl_seconds = ttl_seconds
        self._cache: Dict[str, Dict[str, Any]] = {}

    @classmethod
    def compute_screen_hash(
        cls,
        package_name: Optional[str],
        elements: List[UIElement],
        visible_text: List[str]
    ) -> str:
        """
        Generates a deterministic screen identity hash from package name,
        hierarchy signatures, and visible text.
        """
        hasher = hashlib.sha256()
        hasher.update((package_name or "unknown").encode("utf-8"))

        # Add element signature
        for el in elements:
            sig = f"{el.type}:{el.resource_id or ''}:{el.bounds.get('left')},{el.bounds.get('top')}"
            hasher.update(sig.encode("utf-8"))

        # Add visible text signature
        for text in visible_text:
            hasher.update(text.strip().encode("utf-8"))

        return hasher.hexdigest()[:16]

    def get_cached_context(self, screen_hash: str) -> Optional[ScreenContext]:
        """Retrieves cached ScreenContext if valid and unexpired."""
        entry = self._cache.get(screen_hash)
        if not entry:
            return None

        if time.time() - entry["timestamp"] > self.ttl_seconds:
            # Expired
            del self._cache[screen_hash]
            return None

        return entry["context"]

    def put_cached_context(self, context: ScreenContext) -> None:
        """Stores a ScreenContext keyed by its screen_hash."""
        if not context.screen_hash:
            context.screen_hash = self.compute_screen_hash(
                context.package_name, context.elements, context.visible_text
            )

        self._cache[context.screen_hash] = {
            "context": context,
            "timestamp": time.time()
        }

    def invalidate(self, screen_hash: Optional[str] = None) -> None:
        """Invalidates a specific hash or the entire cache."""
        if screen_hash:
            self._cache.pop(screen_hash, None)
        else:
            self._cache.clear()
