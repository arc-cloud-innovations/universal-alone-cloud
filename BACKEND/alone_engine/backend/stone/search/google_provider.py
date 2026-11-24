"""Google Custom Search API provider for Stone Research Core 1.0 (Section 5)."""
import os
import logging
from typing import List, Optional
import httpx
from urllib.parse import urlparse
from backend.stone.search.base import SearchProvider
from backend.stone.schemas.search import SearchResult

logger = logging.getLogger(__name__)


class GoogleSearchProvider(SearchProvider):
    """Google Custom Search JSON API implementation."""

    def __init__(
        self,
        api_key: Optional[str] = None,
        cx: Optional[str] = None,
        client: Optional[httpx.AsyncClient] = None
    ):
        self.api_key = api_key or os.getenv("GOOGLE_SEARCH_API_KEY", "")
        self.cx = cx or os.getenv("GOOGLE_SEARCH_CX", "")
        self._client = client

    @property
    def provider_name(self) -> str:
        return "google"

    async def health(self) -> bool:
        return bool(self.api_key and self.cx)

    async def search(
        self,
        query: str,
        *,
        max_results: int = 10,
        freshness: Optional[str] = None
    ) -> List[SearchResult]:
        if not await self.health():
            logger.warning("GoogleSearchProvider: Missing API credentials (GOOGLE_SEARCH_API_KEY / GOOGLE_SEARCH_CX).")
            return []

        url = "https://customsearch.googleapis.com/customsearch/v1"
        params = {
            "key": self.api_key,
            "cx": self.cx,
            "q": query,
            "num": min(max(max_results, 1), 10)
        }
        if freshness in ("d", "w", "m", "y"):
            params["dateRestrict"] = freshness

        close_client = False
        client = self._client
        if client is None:
            client = httpx.AsyncClient(timeout=10.0)
            close_client = True

        try:
            resp = await client.get(url, params=params)
            resp.raise_for_status()
            data = resp.json()
            items = data.get("items", [])

            results: List[SearchResult] = []
            for rank, item in enumerate(items, start=1):
                item_url = item.get("link", "")
                parsed = urlparse(item_url)
                domain = parsed.netloc or ""

                # Extract publish date if present in pagemap / metatags
                published_at = None
                pagemap = item.get("pagemap", {})
                metatags = pagemap.get("metatags", [{}])
                if metatags:
                    first_meta = metatags[0]
                    published_at = (
                        first_meta.get("article:published_time")
                        or first_meta.get("date")
                        or first_meta.get("og:article:published_time")
                    )

                results.append(
                    SearchResult(
                        title=item.get("title", ""),
                        url=item_url,
                        snippet=item.get("snippet", ""),
                        domain=domain,
                        published_at=published_at,
                        source_provider="google",
                        rank=rank
                    )
                )
            return results
        except Exception as e:
            logger.error(f"GoogleSearchProvider query failed: {e}")
            return []
        finally:
            if close_client:
                await client.aclose()
