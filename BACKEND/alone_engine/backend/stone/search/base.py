"""Search Provider abstraction for Stone Research Core 1.0 (Section 5).

Provides a common interface for pluggable search engines (Google, Bing, Brave, Mock).
"""
from abc import ABC, abstractmethod
from typing import List, Optional
from backend.stone.schemas.search import SearchResult


class SearchProvider(ABC):
    """Abstract base class for all search provider integrations."""

    @property
    @abstractmethod
    def provider_name(self) -> str:
        """Identifier for the search provider."""
        pass

    @abstractmethod
    async def search(
        self,
        query: str,
        *,
        max_results: int = 10,
        freshness: Optional[str] = None
    ) -> List[SearchResult]:
        """Executes a search query and returns normalized SearchResult items."""
        pass

    @abstractmethod
    async def health(self) -> bool:
        """Checks API availability and credential presence."""
        pass
