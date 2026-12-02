"""Resource and security limits configuration for Stone Research Core 1.0 (Section 33)."""
import os
from pydantic import BaseModel, Field


class ResearchLimits(BaseModel):
    max_searches: int = int(os.getenv("STONE_MAX_SEARCHES", "15"))
    max_sources: int = int(os.getenv("STONE_MAX_SOURCES", "20"))
    max_sources_per_search: int = int(os.getenv("STONE_MAX_SOURCES_PER_SEARCH", "5"))
    max_page_size_bytes: int = int(os.getenv("STONE_MAX_PAGE_SIZE", "500000"))  # 500 KB limit
    max_iterations: int = int(os.getenv("STONE_MAX_ITERATIONS", "4"))
    max_redirect_hops: int = int(os.getenv("STONE_MAX_REDIRECTS", "3"))
    max_total_tokens: int = int(os.getenv("STONE_MAX_TOTAL_TOKENS", "32000"))
    request_timeout_seconds: float = float(os.getenv("STONE_RESEARCH_TIMEOUT", "45.0"))
    fetch_timeout_seconds: float = float(os.getenv("STONE_FETCH_TIMEOUT", "10.0"))
    cache_ttl_seconds: float = float(os.getenv("STONE_CACHE_TTL", "3600.0"))
    require_fresh_for_current: bool = os.getenv("STONE_REQUIRE_FRESH_FOR_CURRENT", "true").lower() == "true"

    @property
    def max_sources_analyzed(self) -> int:
        return self.max_sources

    @property
    def timeout_seconds(self) -> float:
        return self.fetch_timeout_seconds


default_limits = ResearchLimits()
