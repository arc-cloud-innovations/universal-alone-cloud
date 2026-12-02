"""Unit tests for Search Router and Providers."""
import pytest
from backend.stone.search.mock_provider import MockSearchProvider
from backend.stone.search.router import SearchRouter


@pytest.mark.asyncio
async def test_mock_search_provider():
    provider = MockSearchProvider()
    assert await provider.health() is True
    results = await provider.search("Who is Google CEO?")
    assert len(results) > 0
    assert "Sundar Pichai" in results[0].title or "Sundar Pichai" in results[0].snippet


@pytest.mark.asyncio
async def test_search_router_deduplication():
    router = SearchRouter([MockSearchProvider()])
    results = await router.search("Who is Google CEO?")
    urls = [r.url.lower().rstrip("/") for r in results]
    assert len(urls) == len(set(urls))
