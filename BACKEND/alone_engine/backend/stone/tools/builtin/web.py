"""Safe Web Fetcher and Reader Tool for Stone 2.0 (Sections 8, 35).

Enforces:
- Pre-fetch SSRF and private IP blocking via URLSecurity
- Safe request timeouts and strict content size caps (max 500KB)
- HTML parsing and boilerplate removal
- Prompt injection neutralization via PromptInjectionDefense
- External content isolation: web content is untrusted data and can never trigger tools
"""
import time
import httpx
from typing import Dict, Any, Optional
from backend.stone.tools.base import StoneTool
from backend.stone.tools.result import ToolResult
from backend.stone.tools.schemas import ToolPermissionLevel, ActionImpact
from backend.stone.fetch.url_security import URLSecurity
from backend.stone.security.prompt_injection import PromptInjectionDefense
from backend.stone.extraction.text_cleaner import TextCleaner
from backend.stone.extraction.metadata_extractor import MetadataExtractor


class WebFetchTool(StoneTool):
    """Safely opens a URL, fetches webpage content, and extracts sanitized text."""

    name = "web.fetch"
    description = "Safely fetch and read readable text content from a public web page URL."
    input_schema = {
        "type": "object",
        "properties": {
            "url": {
                "type": "string",
                "description": "The public HTTPS/HTTP URL to read"
            },
            "max_length": {
                "type": "integer",
                "description": "Maximum characters of text to return (default 4000)",
                "default": 4000
            }
        },
        "required": ["url"],
        "additionalProperties": False
    }
    output_schema = {
        "type": "object",
        "properties": {
            "url": {"type": "string"},
            "title": {"type": "string"},
            "content": {"type": "string"},
            "char_count": {"type": "integer"}
        }
    }
    permission_level = ToolPermissionLevel.READ_ONLY
    impact = ActionImpact.SAFE
    requires_confirmation = False

    async def execute(self, arguments: Dict[str, Any], context: Optional[Any] = None) -> ToolResult:
        start_t = time.perf_counter()
        url = arguments.get("url", "").strip()
        max_length = min(int(arguments.get("max_length", 4000)), 12000)

        # 1. SSRF & Scheme validation
        is_safe, reason = URLSecurity.is_safe_url(url)
        if not is_safe:
            duration = int((time.perf_counter() - start_t) * 1000)
            return ToolResult.failure_result(
                tool=self.name,
                code="SSRF_BLOCKED",
                message=f"URL rejected by security policy: {reason}",
                duration_ms=duration
            )

        headers = {
            "User-Agent": "StoneResearchBot/2.0 (+https://alone.ai/bot)",
            "Accept": "text/html,application/xhtml+xml,text/plain"
        }

        try:
            async with httpx.AsyncClient(timeout=10.0, follow_redirects=True) as client:
                resp = await client.get(url, headers=headers)
                if resp.status_code >= 400:
                    duration = int((time.perf_counter() - start_t) * 1000)
                    return ToolResult.failure_result(
                        tool=self.name,
                        code="HTTP_ERROR",
                        message=f"HTTP {resp.status_code} returned by host",
                        duration_ms=duration
                    )

                html_content = resp.text[:500_000]

            # 2. Extract metadata & clean text
            meta = MetadataExtractor.extract(html_content)
            title = meta.get("title") or "Web Page"
            clean_text = TextCleaner.clean_html(html_content)

            # 3. Prompt injection neutralization
            sanitized_text = PromptInjectionDefense.sanitize_untrusted_text(clean_text)
            truncated_text = sanitized_text[:max_length]

            duration = int((time.perf_counter() - start_t) * 1000)
            return ToolResult.success_result(
                tool=self.name,
                result={
                    "url": url,
                    "title": title,
                    "content": truncated_text,
                    "char_count": len(truncated_text)
                },
                duration_ms=duration
            )
        except httpx.TimeoutException:
            duration = int((time.perf_counter() - start_t) * 1000)
            return ToolResult.failure_result(
                tool=self.name,
                code="TIMEOUT",
                message="Web page request timed out after 10 seconds",
                duration_ms=duration
            )
        except Exception as e:
            duration = int((time.perf_counter() - start_t) * 1000)
            return ToolResult.failure_result(
                tool=self.name,
                code="FETCH_ERROR",
                message=f"Failed to fetch webpage: {str(e)}",
                duration_ms=duration
            )
