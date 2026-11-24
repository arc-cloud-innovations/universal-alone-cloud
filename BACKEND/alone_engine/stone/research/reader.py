"""STONE 1.0 Web Document Reader.
Extracts clean text, headings, author, publication date, and metadata from web pages.
Safely handles network errors, timeouts, malformed HTML, and blocked content.
"""

from dataclasses import dataclass, field
from typing import List, Dict, Any, Optional
import urllib.request
import urllib.parse
import re
import html
import logging

logger = logging.getLogger(__name__)


@dataclass
class WebDocument:
    url: str
    title: str
    text: str
    headings: List[str] = field(default_factory=list)
    author: Optional[str] = None
    publication_date: Optional[str] = None
    metadata: Dict[str, Any] = field(default_factory=dict)
    links: List[str] = field(default_factory=list)
    passages: List[str] = field(default_factory=list)
    error: Optional[str] = None


class WebReader:
    """Fetches and parses HTML content into clean structured research documents."""

    def __init__(self, timeout: int = 4, user_agent: str = "Mozilla/5.0 (STONE 1.0 Research Engine)"):
        self.timeout = timeout
        self.user_agent = user_agent
        self._cache: Dict[str, WebDocument] = {}

    def fetch(self, url: str) -> WebDocument:
        if url in self._cache:
            return self._cache[url]

        parsed_url = urllib.parse.urlparse(url)
        if not parsed_url.scheme or not parsed_url.netloc:
            doc = WebDocument(url=url, title="Invalid URL", text="", error="Invalid URL scheme or domain")
            self._cache[url] = doc
            return doc

        try:
            req = urllib.request.Request(
                url,
                headers={
                    "User-Agent": self.user_agent,
                    "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
                },
            )
            with urllib.request.urlopen(req, timeout=self.timeout) as response:
                content_type = response.headers.get("Content-Type", "").lower()
                if "text" not in content_type and "html" not in content_type and "json" not in content_type:
                    return WebDocument(url=url, title="Unsupported Content", text="", error=f"Unsupported content type: {content_type}")

                raw_bytes = response.read(1024 * 1024)  # Read up to 1MB
                charset = response.headers.get_content_charset() or "utf-8"
                raw_html = raw_bytes.decode(charset, errors="ignore")

                doc = self.parse_html(url, raw_html)
                self._cache[url] = doc
                return doc

        except urllib.error.HTTPError as e:
            doc = WebDocument(url=url, title=f"HTTP Error {e.code}", text="", error=f"HTTP {e.code}: {e.reason}")
        except urllib.error.URLError as e:
            doc = WebDocument(url=url, title="Connection Error", text="", error=f"Connection failed: {e.reason}")
        except Exception as e:
            doc = WebDocument(url=url, title="Error Reading Page", text="", error=str(e))

        self._cache[url] = doc
        return doc

    def parse_html(self, url: str, raw_html: str) -> WebDocument:
        # 1. Extract title
        title_match = re.search(r"<title[^>]*>(.*?)</title>", raw_html, re.IGNORECASE | re.DOTALL)
        title = html.unescape(title_match.group(1)).strip() if title_match else ""

        # 2. Extract meta tags (author, date, description)
        author = None
        author_match = re.search(r'<meta[^>]*name=["\'](?:author|byl)["\'][^>]*content=["\']([^"\']+)["\']', raw_html, re.I)
        if author_match:
            author = html.unescape(author_match.group(1)).strip()

        pub_date = None
        date_match = re.search(r'<meta[^>]*property=["\'](?:article:published_time|og:published_time)["\'][^>]*content=["\']([^"\']+)["\']', raw_html, re.I)
        if not date_match:
            date_match = re.search(r'<meta[^>]*name=["\'](?:date|pubdate|publication_date)["\'][^>]*content=["\']([^"\']+)["\']', raw_html, re.I)
        if date_match:
            pub_date = date_match.group(1)[:10]

        # 3. Extract Headings (h1, h2, h3)
        heading_matches = re.findall(r"<h[1-3][^>]*>(.*?)</h[1-3]>", raw_html, re.IGNORECASE | re.DOTALL)
        headings = [html.unescape(re.sub(r"<[^>]+>", "", h)).strip() for h in heading_matches if len(h.strip()) > 0]

        # 4. Remove scripts, styles, nav, headers, footers
        clean_html = re.sub(r"<(script|style|nav|footer|header|aside|noscript)[^>]*>.*?</\1>", " ", raw_html, flags=re.DOTALL | re.IGNORECASE)

        # 5. Extract links
        link_matches = re.findall(r'<a[^>]*href=["\']([^"\']+)["\']', clean_html, re.IGNORECASE)
        resolved_links = []
        for lk in link_matches[:20]:
            try:
                resolved = urllib.parse.urljoin(url, lk)
                if resolved.startswith("http"):
                    resolved_links.append(resolved)
            except Exception:
                continue

        # 6. Extract clean text
        text_only = re.sub(r"<[^>]+>", " ", clean_html)
        decoded_text = html.unescape(text_only)
        clean_text = re.sub(r"[ \t\r\f\v]+", " ", decoded_text)
        # Normalize newlines
        clean_text = re.sub(r"\n\s*\n+", "\n\n", clean_text).strip()

        # 7. Extract passages (chunks of 200-500 characters)
        raw_paragraphs = [p.strip() for p in clean_text.split("\n") if len(p.strip()) > 80]
        passages = raw_paragraphs[:30]

        return WebDocument(
            url=url,
            title=title or url,
            text=clean_text[:50000],  # Limit to 50KB clean text
            headings=headings[:15],
            author=author,
            publication_date=pub_date,
            metadata={"domain": urllib.parse.urlparse(url).netloc},
            links=resolved_links[:10],
            passages=passages,
        )
