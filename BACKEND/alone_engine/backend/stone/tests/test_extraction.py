"""Unit tests for HTML extraction and passage splitting."""
import pytest
from backend.stone.extraction.html_extractor import HTMLExtractor
from backend.stone.extraction.metadata_extractor import MetadataExtractor
from backend.stone.extraction.passage_splitter import PassageSplitter


def test_html_extractor_strips_scripts_and_nav():
    sample_html = """
    <html>
        <head><title>Test Page</title><script>alert('bad');</script></head>
        <body>
            <nav><a href="/home">Home</a></nav>
            <main>
                <h1>Article Heading</h1>
                <p>This is the first real paragraph of content.</p>
                <p>This is the second informative paragraph.</p>
            </main>
            <footer>Copyright 2026</footer>
        </body>
    </html>
    """
    text = HTMLExtractor.extract_text(sample_html)
    assert "alert" not in text
    assert "Home" not in text
    assert "Copyright" not in text
    assert "This is the first real paragraph of content." in text


def test_metadata_extractor():
    sample_html = """
    <html>
        <head>
            <title>Alphabet Investor Relations</title>
            <meta name="author" content="Corporate Secretary" />
            <meta property="article:published_time" content="2026-02-15" />
            <link rel="canonical" href="https://abc.xyz/investor/" />
        </head>
        <body><p>Content</p></body>
    </html>
    """
    meta = MetadataExtractor.extract(sample_html)
    assert meta["title"] == "Alphabet Investor Relations"
    assert meta["author"] == "Corporate Secretary"
    assert meta["published_at"] == "2026-02-15"
    assert meta["canonical_url"] == "https://abc.xyz/investor/"


def test_passage_splitter():
    splitter = PassageSplitter(target_words=20, overlap_words=5)
    text = (
        "Paragraph one has several informative words describing the subject in depth. "
        "It provides background and context.\n\n"
        "Paragraph two continues the explanation with additional technical parameters and details."
    )
    passages = splitter.split_passages(clean_text=text, source_id="src_123")
    assert len(passages) >= 2
    assert all(p.source_id == "src_123" for p in passages)
