"""HTML Text Extractor for Stone Research Core 1.0 (Section 7).

Extracts clean readable article text from raw HTML, stripping navigation, scripts,
footers, and boilerplates.
"""
from html.parser import HTMLParser
from typing import List
from backend.stone.extraction.text_cleaner import TextCleaner

SKIP_TAGS = {
    "script",
    "style",
    "noscript",
    "nav",
    "header",
    "footer",
    "aside",
    "svg",
    "form",
    "iframe",
    "button",
    "input",
    "select",
}

BLOCK_TAGS = {
    "p",
    "h1",
    "h2",
    "h3",
    "h4",
    "h5",
    "h6",
    "div",
    "article",
    "section",
    "main",
    "li",
    "blockquote",
    "tr",
    "td",
    "th",
}


class _CleanHTMLParser(HTMLParser):
    def __init__(self):
        super().__init__()
        self.pieces: List[str] = []
        self._skip_depth = 0

    def handle_starttag(self, tag: str, attrs: list):
        tag_lower = tag.lower()
        if tag_lower in SKIP_TAGS:
            self._skip_depth += 1
            return

        if self._skip_depth == 0 and tag_lower in BLOCK_TAGS:
            self.pieces.append("\n")

    def handle_endtag(self, tag: str):
        tag_lower = tag.lower()
        if tag_lower in SKIP_TAGS:
            if self._skip_depth > 0:
                self._skip_depth -= 1
            return

        if self._skip_depth == 0 and tag_lower in BLOCK_TAGS:
            self.pieces.append("\n")

    def handle_data(self, data: str):
        if self._skip_depth == 0:
            self.pieces.append(data)


class HTMLExtractor:
    """Extracts text content from HTML without external binary or C-extension dependencies."""

    @classmethod
    def extract_text(cls, html: str) -> str:
        if not html:
            return ""

        # If it doesn't look like HTML (e.g. plain text response), just clean it directly
        if "<html" not in html.lower() and "<body" not in html.lower() and "<div" not in html.lower() and "<p" not in html.lower():
            return TextCleaner.clean(html)

        parser = _CleanHTMLParser()
        try:
            parser.feed(html)
        except Exception:
            pass

        raw_text = "".join(parser.pieces)
        return TextCleaner.clean(raw_text)
