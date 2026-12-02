"""STONE 1.0 Evidence Source Model.
Represents verified information sources with metadata and reliability scoring.
"""

from dataclasses import dataclass, field
from typing import Optional, Dict, Any
import hashlib
import time
import urllib.parse


@dataclass
class Source:
    id: str
    url: str
    title: str
    domain: str
    author: Optional[str] = None
    publication_date: Optional[str] = None
    source_type: str = "web"  # primary, secondary, academic, news, official
    reliability_score: float = 1.0
    retrieval_timestamp: float = field(default_factory=time.time)
    metadata: Dict[str, Any] = field(default_factory=dict)

    @classmethod
    def create(
        cls,
        url: str,
        title: str,
        author: Optional[str] = None,
        publication_date: Optional[str] = None,
        source_type: str = "web",
        metadata: Optional[Dict[str, Any]] = None,
    ) -> "Source":
        # Deterministic source ID based on normalized URL
        norm_url = url.strip().rstrip("/").lower()
        source_id = f"src_{hashlib.sha256(norm_url.encode()).hexdigest()[:12]}"

        domain = ""
        try:
            domain = urllib.parse.urlparse(url).netloc.lower()
        except Exception:
            pass

        # Reliability initial estimate based on domain
        reliability = 1.0
        if any(d in domain for d in ["gov", "edu", "org", "nature.com", "science.org", "arxiv.org"]):
            reliability = 1.5
            source_type = "academic" if "arxiv" in domain or "nature" in domain else "primary"
        elif any(d in domain for d in ["reuters.com", "bloomberg.com", "bbc.com", "apnews.com"]):
            reliability = 1.4
            source_type = "news"

        return cls(
            id=source_id,
            url=url,
            title=title or domain,
            domain=domain,
            author=author,
            publication_date=publication_date,
            source_type=source_type,
            reliability_score=reliability,
            metadata=metadata or {},
        )
