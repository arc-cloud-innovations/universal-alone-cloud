"""Metadata Extractor for Stone Research Core 1.0 (Section 7).

Parses HTML documents using standard library HTMLParser to extract metadata:
title, author, published date, canonical URL, and description.
"""
from html.parser import HTMLParser
from typing import Dict, Optional


class _MetadataHTMLParser(HTMLParser):
    def __init__(self):
        super().__init__()
        self.title: Optional[str] = None
        self.author: Optional[str] = None
        self.published_at: Optional[str] = None
        self.canonical_url: Optional[str] = None
        self.description: Optional[str] = None

        self._in_title = False
        self._title_buffer = []

    def handle_starttag(self, tag: str, attrs: list):
        tag_lower = tag.lower()
        attr_dict = {k.lower(): v for k, v in attrs if v is not None}

        if tag_lower == "title" and self.title is None:
            self._in_title = True

        elif tag_lower == "meta":
            name = attr_dict.get("name", "").lower()
            prop = attr_dict.get("property", "").lower()
            content = attr_dict.get("content", "").strip()

            # Author
            if name in ("author", "byl", "article:author") or prop == "article:author":
                if not self.author and content:
                    self.author = content

            # Published date
            if (
                name in ("date", "pubdate", "publishdate", "article:published_time", "dc.date.issued")
                or prop in ("article:published_time", "og:pubdate")
            ):
                if not self.published_at and content:
                    self.published_at = content

            # Description
            if name in ("description", "og:description") or prop == "og:description":
                if not self.description and content:
                    self.description = content

            # Og Title fallback
            if prop == "og:title" and not self.title and content:
                self.title = content

            # Og URL fallback
            if prop == "og:url" and not self.canonical_url and content:
                self.canonical_url = content

        elif tag_lower == "link":
            rel = attr_dict.get("rel", "").lower()
            href = attr_dict.get("href", "").strip()
            if rel == "canonical" and href and not self.canonical_url:
                self.canonical_url = href

    def handle_endtag(self, tag: str):
        if tag.lower() == "title":
            self._in_title = False
            if self._title_buffer and not self.title:
                self.title = "".join(self._title_buffer).strip()

    def handle_data(self, data: str):
        if self._in_title:
            self._title_buffer.append(data)


class MetadataExtractor:
    """Extracts structured document metadata from HTML strings."""

    @classmethod
    def extract(cls, html: str) -> Dict[str, Optional[str]]:
        if not html:
            return {
                "title": None,
                "author": None,
                "published_at": None,
                "canonical_url": None,
                "description": None,
            }

        parser = _MetadataHTMLParser()
        try:
            parser.feed(html)
        except Exception:
            pass

        return {
            "title": parser.title,
            "author": parser.author,
            "published_at": parser.published_at,
            "canonical_url": parser.canonical_url,
            "description": parser.description,
        }
