"""STONE 1.0 Search Result Parser.
Normalizes, sanitizes, and cleans search engine responses.
"""

from typing import List
import re
import urllib.parse
from stone.search.search_provider import SearchResult


class ResultParser:
    """Parses raw search result payloads into clean, canonical SearchResult entities."""

    TRACKING_PARAMS = {"utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "fbclid", "gclid"}

    def clean_url(self, raw_url: str) -> str:
        """Strip tracking parameters and fragments from URLs."""
        try:
            parsed = urllib.parse.urlparse(raw_url)
            query_pairs = urllib.parse.parse_qsl(parsed.query)
            cleaned_pairs = [(k, v) for k, v in query_pairs if k.lower() not in self.TRACKING_PARAMS]
            new_query = urllib.parse.urlencode(cleaned_pairs)
            return urllib.parse.urlunparse((
                parsed.scheme,
                parsed.netloc,
                parsed.path,
                parsed.params,
                new_query,
                "",  # remove fragment
            ))
        except Exception:
            return raw_url

    def clean_text(self, text: str) -> str:
        """Remove HTML tags, redundant whitespaces, and escape sequences."""
        if not text:
            return ""
        # Strip HTML tags
        no_html = re.sub(r"<[^>]+>", " ", text)
        # Normalize whitespace
        cleaned = re.sub(r"\s+", " ", no_html).strip()
        return cleaned

    def parse(self, results: List[SearchResult]) -> List[SearchResult]:
        parsed_results: List[SearchResult] = []
        for r in results:
            cleaned_url = self.clean_url(r.url)
            cleaned_title = self.clean_text(r.title)
            cleaned_snippet = self.clean_text(r.snippet)
            parsed_results.append(
                SearchResult(
                    title=cleaned_title,
                    url=cleaned_url,
                    snippet=cleaned_snippet,
                    provider=r.provider,
                    rank=r.rank,
                    published_date=r.published_date,
                    domain=r.domain,
                    metadata=r.metadata,
                )
            )
        return parsed_results
