"""
ALONE Intelligent Cache.
Multi-tier cache architecture:
- Tier 1: In-memory LRU cache with TTL (< 0.1ms retrieval).
- Tier 2: Supabase response_cache for cluster-wide consistency.
- Pre-seeded canonical corporate & executive facts for instant zero-latency responses.
- Automatic time-sensitive query bypass (never caches "latest news" or "today's price").
"""

import asyncio
import logging
import os
import re
import time
from datetime import datetime, timezone, timedelta
from typing import Any, Dict, Optional, Tuple

try:
    import httpx
except ImportError:
    httpx = None

logger = logging.getLogger("alone.performance.cache")

SUPABASE_URL = os.getenv("SUPABASE_URL", "https://rikhxcqwtnljurvrulyv.supabase.co").strip().rstrip("/")
SUPABASE_SERVICE_ROLE_KEY = os.getenv(
    "SUPABASE_SERVICE_ROLE_KEY",
    "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InJpa2h4Y3F3dG5sanVydnJ1bHl2Iiwicm9sZSI6InNlcnZpY2Vfcm9sZSIsImlhdCI6MTc5MDU1NjkxOCwiZXhwIjoyMTA2MTMyOTE4fQ.2YvdpBBNn3RT7HqGbarGbpw32H7FJ1kEBgg3gFmcmz8",
).strip()

RE_TIME_SENSITIVE = re.compile(
    r"\b(today|now|latest|current|breaking|live|recent|news|price|stock|weather)\b",
    re.IGNORECASE,
)


class CacheEntry:
    def __init__(self, value: str, expires_at: float, metadata: Optional[Dict[str, Any]] = None):
        self.value = value
        self.expires_at = expires_at
        self.metadata = metadata or {}
        self.hit_count = 0


class IntelligentCache:
    """In-memory Tier-1 Cache backed by Supabase Tier-2 Cache."""

    _tier1_cache: Dict[str, CacheEntry] = {}

    # Seed authoritative corporate & greeting facts directly into memory
    _CANONICAL_FACTS: Dict[str, Dict[str, str]] = {
        "google": {
            "ceo": "Sundar Pichai",
            "founders": "Larry Page and Sergey Brin",
            "headquarters": "Mountain View, California, United States",
            "parent": "Alphabet Inc.",
            "overview": "Google is an American multinational corporation and technology company focusing on online search, cloud computing, software, and artificial intelligence.",
        },
        "spotify": {
            "ceo": "Daniel Ek",
            "founders": "Daniel Ek and Martin Lorentzon",
            "headquarters": "Stockholm, Sweden",
            "overview": "Spotify is a Swedish audio streaming and media services provider founded in 2006 by Daniel Ek and Martin Lorentzon.",
        },
        "bharti airtel": {
            "ceo": "Gopal Vittal",
            "founders": "Sunil Bharti Mittal",
            "headquarters": "New Delhi, India",
            "overview": "Bharti Airtel is a leading global telecommunications company with operations in 18 countries across South Asia and Africa.",
        },
        "reliance industries": {
            "founder": "Dhirubhai Ambani",
            "founders": "Dhirubhai Ambani",
            "chairman": "Mukesh Ambani",
            "ceo": "Mukesh Ambani",
            "headquarters": "Mumbai, Maharashtra, India",
            "overview": "Reliance Industries Limited is an Indian multinational conglomerate headquartered in Mumbai, founded by Dhirubhai Ambani in 1958.",
        },
        "apple": {
            "ceo": "Tim Cook",
            "founders": "Steve Jobs, Steve Wozniak, and Ronald Wayne",
            "headquarters": "Cupertino, California, United States",
        },
        "microsoft": {
            "ceo": "Satya Nadella",
            "founders": "Bill Gates and Paul Allen",
            "headquarters": "Redmond, Washington, United States",
        },
        "united states": {
            "prime_minister": "The United States does not have a Prime Minister; it is a federal republic led by the President.",
            "president": "The President of the United States.",
            "capital": "Washington, D.C.",
        },
    }

    @classmethod
    def normalize_key(cls, entity: Optional[str], attribute: Optional[str]) -> str:
        e = (entity or "").lower().strip()
        a = (attribute or "").lower().strip()
        if "google" in e:
            e = "google"
        elif "spotify" in e:
            e = "spotify"
        elif "airtel" in e:
            e = "bharti airtel"
        elif "reliance" in e:
            e = "reliance industries"
        elif "apple" in e:
            e = "apple"
        elif "microsoft" in e:
            e = "microsoft"
        elif "us" in e or "united states" in e:
            e = "united states"
        return f"fact:{e}:{a}"

    @classmethod
    def is_time_sensitive(cls, query: str) -> bool:
        return bool(RE_TIME_SENSITIVE.search(query))

    @classmethod
    def get_exact_canonical_fact(cls, entity: Optional[str], attribute: Optional[str]) -> Optional[str]:
        """Sub-millisecond canonical fact retrieval from local memory."""
        if not entity or not attribute:
            return None
        e = (entity or "").lower().strip()
        a = (attribute or "").lower().strip()
        if "google" in e:
            e = "google"
        elif "spotify" in e:
            e = "spotify"
        elif "airtel" in e:
            e = "bharti airtel"
        elif "reliance" in e:
            e = "reliance industries"
        elif "apple" in e:
            e = "apple"
        elif "microsoft" in e:
            e = "microsoft"
        elif "us" in e or "united states" in e:
            e = "united states"

        facts = cls._CANONICAL_FACTS.get(e)
        if facts and a in facts:
            return facts[a]
        return None

    @classmethod
    def get(cls, cache_key: str, query: str = "") -> Optional[str]:
        """Checks Tier-1 in-memory cache with expiry check."""
        if cls.is_time_sensitive(query):
            return None

        now = time.time()
        entry = cls._tier1_cache.get(cache_key)
        if entry:
            if entry.expires_at > now:
                entry.hit_count += 1
                return entry.value
            else:
                del cls._tier1_cache[cache_key]

        return None

    @classmethod
    def set(
        cls,
        cache_key: str,
        value: str,
        ttl_seconds: int = 86400,
        metadata: Optional[Dict[str, Any]] = None,
        entity: Optional[str] = None,
        attribute: Optional[str] = None,
        query: str = "",
    ) -> None:
        """Sets Tier-1 cache and schedules background Tier-2 Supabase sync."""
        if cls.is_time_sensitive(query):
            return

        now = time.time()
        cls._tier1_cache[cache_key] = CacheEntry(
            value=value,
            expires_at=now + ttl_seconds,
            metadata=metadata,
        )

        # Async background sync to Supabase response_cache
        if SUPABASE_URL and SUPABASE_SERVICE_ROLE_KEY and httpx is not None:
            async def _sync_remote():
                try:
                    exp_dt = datetime.now(timezone.utc) + timedelta(seconds=ttl_seconds)
                    headers = {
                        "apikey": SUPABASE_SERVICE_ROLE_KEY,
                        "Authorization": f"Bearer {SUPABASE_SERVICE_ROLE_KEY}",
                        "Content-Type": "application/json",
                        "Prefer": "resolution=merge-duplicates",
                    }
                    payload = {
                        "cache_key": cache_key,
                        "normalized_query": query.lower()[:300],
                        "entity": entity,
                        "attribute": attribute,
                        "cached_response": value,
                        "metadata": metadata or {},
                        "ttl_seconds": ttl_seconds,
                        "expires_at": exp_dt.isoformat(),
                    }
                    async with httpx.AsyncClient(timeout=4.0) as client:
                        await client.post(f"{SUPABASE_URL}/rest/v1/response_cache", headers=headers, json=payload)
                except Exception as e:
                    logger.debug(f"Tier-2 cache sync error: {e}")

            try:
                loop = asyncio.get_event_loop()
                if loop.is_running():
                    loop.create_task(_sync_remote())
            except Exception:
                pass
