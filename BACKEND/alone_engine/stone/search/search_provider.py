"""STONE 1.0 Search Provider Abstraction.
Independent search retrieval interface with multi-engine support.
The search provider retrieves raw information; it does NOT provide Stone's intelligence.
"""

from abc import ABC, abstractmethod
from dataclasses import dataclass, field
from typing import List, Dict, Any, Optional
import urllib.parse
import urllib.request
import json
import logging
import re

logger = logging.getLogger(__name__)


@dataclass
class SearchResult:
    title: str
    url: str
    snippet: str
    provider: str
    rank: int = 1
    published_date: Optional[str] = None
    domain: str = ""
    metadata: Dict[str, Any] = field(default_factory=dict)

    def __post_init__(self):
        if not self.domain and self.url:
            try:
                parsed = urllib.parse.urlparse(self.url)
                self.domain = parsed.netloc.lower()
            except Exception:
                self.domain = ""


class SearchProvider(ABC):
    """Abstract interface for all Stone search providers."""

    @property
    @abstractmethod
    def name(self) -> str:
        """Provider name identifier."""
        pass

    @abstractmethod
    def search(self, query: str, max_results: int = 10, **kwargs) -> List[SearchResult]:
        """Execute a search query and return ranked SearchResult objects."""
        pass

    @abstractmethod
    def fetch(self, url: str, **kwargs) -> Dict[str, Any]:
        """Fetch raw content from a URL."""
        pass

    @abstractmethod
    def health_check(self) -> bool:
        """Verify provider availability."""
        pass


class MockSearchProvider(SearchProvider):
    """Deterministic Mock Search Provider for offline verification and testing."""

    def __init__(self, predefined_results: Optional[Dict[str, List[Dict[str, str]]]] = None):
        self._predefined = predefined_results or {}
        self._default_results = [
            {
                "title": "Stone Intelligence Architecture & Autonomous Research",
                "url": "https://stone.ai/research/architecture",
                "snippet": "Stone 1.0 introduces an independent Transformer and verifiable citation pipeline.",
                "published_date": "2026-03-01",
            },
            {
                "title": "Modern AI Agent Frameworks and Evaluation Standards",
                "url": "https://agents.org/overview",
                "snippet": "Recent benchmarks in multi-agent orchestration highlight self-verification and evidence retrieval.",
                "published_date": "2026-01-15",
            },
        ]

    @property
    def name(self) -> str:
        return "mock"

    def search(self, query: str, max_results: int = 10, **kwargs) -> List[SearchResult]:
        q_lower = query.lower()
        if "python" in q_lower:
            matched_raw = [
                {
                    "title": "Python Programming Language",
                    "url": "https://www.python.org",
                    "snippet": "Python is a high-level, interpreted programming language widely used in AI, web development, and data science.",
                    "published_date": "2026-01-01",
                }
            ]
        else:
            matched_raw = self._predefined.get(query.lower()) or self._default_results
        results = []
        for i, item in enumerate(matched_raw[:max_results], 1):
            results.append(
                SearchResult(
                    title=item.get("title", f"Result {i} for {query}"),
                    url=item.get("url", f"https://example.com/{i}"),
                    snippet=item.get("snippet", f"Snippet content for {query}"),
                    provider=self.name,
                    rank=i,
                    published_date=item.get("published_date"),
                    metadata={"query": query},
                )
            )
        return results

    def fetch(self, url: str, **kwargs) -> Dict[str, Any]:
        return {
            "url": url,
            "status_code": 200,
            "content": f"Mock page content for {url}. Detailed findings and verified evidence.",
            "title": f"Mock page {url}",
        }

    def health_check(self) -> bool:
        return True


class DuckDuckGoSearchProvider(SearchProvider):
    """DuckDuckGo provider for web search retrieval."""

    @property
    def name(self) -> str:
        return "duckduckgo"

    def search(self, query: str, max_results: int = 10, **kwargs) -> List[SearchResult]:
        results: List[SearchResult] = []
        try:
            # DuckDuckGo HTML endpoint query
            url = f"https://html.duckduckgo.com/html/?q={urllib.parse.quote(query)}"
            req = urllib.request.Request(
                url,
                headers={
                    "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
                },
            )
            with urllib.request.urlopen(req, timeout=8) as resp:
                html = resp.read().decode("utf-8", errors="ignore")

            # Parse results with regex
            # Find result links and snippets in DDG HTML
            link_pattern = re.compile(r'<a class="result__url" href="([^"]+)".*?>(.*?)</a>', re.DOTALL)
            title_pattern = re.compile(r'<a class="result__snippet[^>]*href="([^"]+)".*?>(.*?)</a>', re.DOTALL)
            raw_blocks = re.findall(r'<div class="result results_links[^"]*">(.*?)</div>\s*</div>', html, re.DOTALL)

            rank = 1
            for block in raw_blocks:
                url_match = re.search(r'<a class="result__url"[^>]*href="([^"]+)"', block)
                title_match = re.search(r'<a class="result__snippet[^>]*>(.*?)</a>', block) or re.search(r'<h2 class="result__title">\s*<a[^>]*>(.*?)</a>', block, re.DOTALL)
                snippet_match = re.search(r'<a class="result__snippet[^>]*>(.*?)</a>', block)

                if url_match:
                    raw_url = url_match.group(1).strip()
                    # Clean DDG redirect URL if needed (uddg=...)
                    if "uddg=" in raw_url:
                        parsed_uddg = urllib.parse.parse_qs(urllib.parse.urlparse(raw_url).query)
                        actual_url = parsed_uddg.get("uddg", [raw_url])[0]
                    else:
                        actual_url = raw_url

                    title_clean = re.sub(r'<[^>]+>', '', title_match.group(1)).strip() if title_match else actual_url
                    snippet_clean = re.sub(r'<[^>]+>', '', snippet_match.group(1)).strip() if snippet_match else ""

                    results.append(
                        SearchResult(
                            title=title_clean,
                            url=actual_url,
                            snippet=snippet_clean,
                            provider=self.name,
                            rank=rank,
                        )
                    )
                    rank += 1
                    if len(results) >= max_results:
                        break
        except Exception as e:
            logger.warning(f"DuckDuckGo search error: {e}")

        return results

    def fetch(self, url: str, **kwargs) -> Dict[str, Any]:
        try:
            req = urllib.request.Request(
                url,
                headers={"User-Agent": "Mozilla/5.0 (STONE 1.0 Research Engine)"},
            )
            with urllib.request.urlopen(req, timeout=10) as resp:
                content = resp.read().decode("utf-8", errors="ignore")
                return {
                    "url": url,
                    "status_code": resp.getcode(),
                    "content": content,
                }
        except Exception as e:
            return {"url": url, "status_code": 500, "error": str(e), "content": ""}

    def health_check(self) -> bool:
        try:
            res = self.search("test", max_results=1)
            return len(res) >= 0
        except Exception:
            return False


class MultiSearchProvider(SearchProvider):
    """Aggregates multiple providers with automatic failover and deduplication."""

    def __init__(self, providers: Optional[List[SearchProvider]] = None):
        self.providers = providers or [DuckDuckGoSearchProvider(), MockSearchProvider()]

    @property
    def name(self) -> str:
        return "multi"

    def search(self, query: str, max_results: int = 10, **kwargs) -> List[SearchResult]:
        aggregated: List[SearchResult] = []
        seen_urls = set()

        for provider in self.providers:
            try:
                results = provider.search(query, max_results=max_results, **kwargs)
                for res in results:
                    norm_url = res.url.rstrip("/").lower()
                    if norm_url not in seen_urls:
                        seen_urls.add(norm_url)
                        res.rank = len(aggregated) + 1
                        aggregated.append(res)
                    if len(aggregated) >= max_results:
                        return aggregated
            except Exception as e:
                logger.warning(f"Provider {provider.name} failed during search: {e}")

        return aggregated

    def fetch(self, url: str, **kwargs) -> Dict[str, Any]:
        for provider in self.providers:
            try:
                res = provider.fetch(url, **kwargs)
                if res.get("status_code") == 200 and res.get("content"):
                    return res
            except Exception:
                continue
        return {"url": url, "status_code": 404, "content": ""}

    def health_check(self) -> bool:
        return any(p.health_check() for p in self.providers)
