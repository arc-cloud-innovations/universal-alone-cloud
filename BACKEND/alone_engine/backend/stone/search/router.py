"""Search Router for Stone Research Core 1.0 (Section 5).

Handles search provider routing, fallback execution, and result deduplication.
"""
import logging
from typing import List, Optional
from urllib.parse import urlparse
from backend.stone.search.base import SearchProvider
from backend.stone.search.mock_provider import MockSearchProvider
from backend.stone.search.google_provider import GoogleSearchProvider
from backend.stone.search.bing_provider import BingSearchProvider
from backend.stone.search.brave_provider import BraveSearchProvider
from backend.stone.schemas.search import SearchResult

logger = logging.getLogger(__name__)


class SearchRouter:
    """Routes search queries to configured providers with automatic fallbacks."""

    def __init__(
        self,
        providers: Optional[List[SearchProvider]] = None,
        *,
        fallback_to_mock: bool = True
    ):
        if providers:
            self.providers = providers
        else:
            # Auto-detect available providers from environment
            detected: List[SearchProvider] = []
            google = GoogleSearchProvider()
            if google.api_key and google.cx:
                detected.append(google)

            bing = BingSearchProvider()
            if bing.api_key:
                detected.append(bing)

            brave = BraveSearchProvider()
            if brave.api_key:
                detected.append(brave)

            if not detected and fallback_to_mock:
                detected.append(MockSearchProvider())

            self.providers = detected

    def _normalize_url(self, url: str) -> str:
        """Strips query parameters and fragments for duplicate detection."""
        try:
            parsed = urlparse(url)
            clean_path = parsed.path.rstrip("/")
            return f"{parsed.scheme}://{parsed.netloc}{clean_path}".lower()
        except Exception:
            return url.strip().lower()

    async def search(
        self,
        query: str,
        *,
        max_results: int = 10,
        freshness: Optional[str] = None
    ) -> List[SearchResult]:
        """Queries the providers in order until results are found.
        Deduplicates results by normalized URL.
        """
        all_results: List[SearchResult] = []
        seen_urls = set()

        for provider in self.providers:
            try:
                results = await provider.search(query, max_results=max_results, freshness=freshness)
                if results:
                    for res in results:
                        norm = self._normalize_url(res.url)
                        if norm not in seen_urls:
                            seen_urls.add(norm)
                            all_results.append(res)
                    if all_results:
                        break
            except Exception as e:
                logger.warning(f"Provider {provider.provider_name} failed for query '{query}': {e}")
                continue

        # If all configured external providers failed, fallback to mock if available
        if not all_results:
            for provider in self.providers:
                if isinstance(provider, MockSearchProvider):
                    results = await provider.search(query, max_results=max_results, freshness=freshness)
                    return results

        return all_results[:max_results]
