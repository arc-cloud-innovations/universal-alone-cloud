"""Webpage and query cache for Stone Research Core 1.0 (Section 6 & 11)."""
import time
import hashlib
from typing import Any, Dict, Optional, Tuple


class FetchCache:
    """Thread-safe in-memory cache with TTL expiration for fetched web content."""

    def __init__(self, default_ttl_seconds: int = 3600):
        self.default_ttl = default_ttl_seconds
        # key -> (payload, expire_timestamp)
        self._store: Dict[str, Tuple[Any, float]] = {}

    def _hash_key(self, key: str) -> str:
        return hashlib.sha256(key.strip().lower().encode("utf-8")).hexdigest()

    def get(self, key: str) -> Optional[Any]:
        hashed = self._hash_key(key)
        if hashed not in self._store:
            return None
        payload, expire_at = self._store[hashed]
        if time.time() > expire_at:
            del self._store[hashed]
            return None
        return payload

    def set(self, key: str, value: Any, ttl_seconds: Optional[int] = None) -> None:
        hashed = self._hash_key(key)
        ttl = ttl_seconds if ttl_seconds is not None else self.default_ttl
        expire_at = time.time() + ttl
        self._store[hashed] = (value, expire_at)

    def clear(self) -> None:
        self._store.clear()

    def size(self) -> int:
        # Purge expired items
        now = time.time()
        expired = [k for k, (_, exp) in self._store.items() if now > exp]
        for k in expired:
            del self._store[k]
        return len(self._store)
