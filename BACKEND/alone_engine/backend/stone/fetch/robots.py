"""Robots.txt parser and compliance validator for Stone Research Core 1.0 (Section 6)."""
import logging
from urllib.parse import urlparse
import urllib.robotparser
from typing import Dict, Optional
import httpx

logger = logging.getLogger(__name__)


class RobotsValidator:
    """Manages robots.txt caching and URL fetch permission checks."""

    def __init__(self, user_agent: str = "StoneResearchBot/1.0"):
        self.user_agent = user_agent
        self._parsers: Dict[str, Optional[urllib.robotparser.RobotFileParser]] = {}

    async def can_fetch(self, url: str, client: Optional[httpx.AsyncClient] = None) -> bool:
        """Determines if the URL can be fetched according to robots.txt."""
        try:
            parsed = urlparse(url)
            origin = f"{parsed.scheme}://{parsed.netloc}"
            robots_url = f"{origin}/robots.txt"

            if origin not in self._parsers:
                parser = urllib.robotparser.RobotFileParser()
                parser.set_url(robots_url)

                close_client = False
                c = client
                if c is None:
                    c = httpx.AsyncClient(timeout=3.0)
                    close_client = True

                try:
                    resp = await c.get(robots_url)
                    if resp.status_code == 200:
                        parser.parse(resp.text.splitlines())
                        self._parsers[origin] = parser
                    else:
                        # Non-200 robots.txt generally allows crawling
                        self._parsers[origin] = None
                except Exception:
                    self._parsers[origin] = None
                finally:
                    if close_client:
                        await c.aclose()

            parser = self._parsers.get(origin)
            if parser is None:
                return True

            return parser.can_fetch(self.user_agent, url)
        except Exception as e:
            logger.debug(f"Robots check error for {url}: {e}")
            return True  # Fallback to permissive on parse errors
