"""Brave Search API provider for Stone Research Core 1.0 (Section 5)."""
import os
import logging
from typing import List, Optional
import httpx
from urllib.parse import urlparse
from backend.stone.search.base import SearchProvider
from backend.stone.schemas.search import SearchResult

logger = logging.getLogger(__name__)


class BraveSearchProvider(SearchProvider):
    """Brave Search API implementation."""

    def __init__(
        self,
        api_key: Optional[str] = None,
        client: Optional[httpx.AsyncClient] = None
    ):
        self.api_key = api_key or os.getenv("BRAVE_SEARCH_API_KEY", "")
        self._client = client

    @property
    def provider_name(self) -> str:
        return "brave"

    async def health(self) -> bool:
        return bool(self.api_key)

    async def search(
        self,
        query: str,
        *,
        max_results: int = 10,
        freshness: Optional[str] = None
    ) -> List[SearchResult]:
        if not await self.health():
            logger.warning("BraveSearchProvider: Missing BRAVE_SEARCH_API_KEY.")
            return []

        url = "https://api.search.brave.com/res/v1/web/search"
        headers = {
            "Accept": "application/json",
            "Accept-Encoding": "gzip",
            "X-Subscription-Token": self.api_key
        }
        params = {
            "q": query,
            "count": min(max(max_results, 1), 20)
        }
        if freshness:
            params["freshness"] = freshness

        close_client = False
        client = self._client
        if client is None:
            client = httpx.AsyncClient(timeout=10.0)
            close_client = True

        try:
            resp = await client.get(url, headers=headers, params=params)
            resp.raise_for_status()
            data = resp.json()
            web_results = data.get("web", {}).get("results", [])

            results: List[SearchResult] = []
            for rank, item in enumerate(web_results, start=1):
                item_url = item.get("url", "")
                domain = urlparse(item_url).netloc or ""
                results.append(
                    SearchResult(
                        title=item.get("title", ""),
                        url=item_url,
                        snippet=item.get("description", ""),
                        domain=domain,
                        published_at=item.get("page_age"),
                        source_provider="brave",
                        rank=rank
                    )
                )
            return results
        except Exception as e:
            logger.error(f"BraveSearchProvider query failed: {e}")
            return []
        finally:
            if close_client:
                await client.aclose()
