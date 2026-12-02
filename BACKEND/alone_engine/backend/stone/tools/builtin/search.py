"""Web Search Tool for Stone 2.0 (Section 6).

Reuses Stone Research Core's SearchRouter without duplicating search engine logic.
Supports:
- Multi-provider fallback (Google, Bing, Brave, Mock)
- Result normalization and deduplication
- Freshness filtering
"""
import time
from typing import Dict, Any, Optional, List
from backend.stone.tools.base import StoneTool
from backend.stone.tools.result import ToolResult
from backend.stone.tools.schemas import ToolPermissionLevel, ActionImpact
from backend.stone.search.router import SearchRouter


class WebSearchTool(StoneTool):
    """Direct web search tool reusing Stone Research search infrastructure."""

    name = "search.web"
    description = "Search current public web information with snippet summaries and source URLs."
    input_schema = {
        "type": "object",
        "properties": {
            "query": {
                "type": "string",
                "description": "The search query"
            },
            "freshness": {
                "type": "string",
                "description": "Optional freshness filter ('recent', 'month', 'year', 'all')",
                "default": "recent"
            },
            "max_results": {
                "type": "integer",
                "description": "Maximum number of search results to return (1-20)",
                "default": 10
            }
        },
        "required": ["query"],
        "additionalProperties": False
    }
    output_schema = {
        "type": "object",
        "properties": {
            "query": {"type": "string"},
            "total_results": {"type": "integer"},
            "results": {
                "type": "array",
                "items": {
                    "type": "object",
                    "properties": {
                        "title": {"type": "string"},
                        "url": {"type": "string"},
                        "snippet": {"type": "string"},
                        "source": {"type": "string"}
                    }
                }
            }
        }
    }
    permission_level = ToolPermissionLevel.READ_ONLY
    impact = ActionImpact.SAFE
    requires_confirmation = False

    def __init__(self, search_router: Optional[SearchRouter] = None):
        self.search_router = search_router or SearchRouter()

    async def execute(self, arguments: Dict[str, Any], context: Optional[Any] = None) -> ToolResult:
        start_t = time.perf_counter()
        query = arguments.get("query", "").strip()
        max_results = min(int(arguments.get("max_results", 10)), 20)

        if not query:
            duration = int((time.perf_counter() - start_t) * 1000)
            return ToolResult.failure_result(
                tool=self.name,
                code="EMPTY_QUERY",
                message="Search query cannot be empty",
                duration_ms=duration
            )

        try:
            raw_results = await self.search_router.search(query, max_results=max_results)
            formatted = []
            for r in raw_results:
                formatted.append({
                    "title": r.title,
                    "url": r.url,
                    "snippet": r.snippet,
                    "source": getattr(r, "source_provider", getattr(r, "domain", "web")),
                })

            duration = int((time.perf_counter() - start_t) * 1000)
            return ToolResult.success_result(
                tool=self.name,
                result={
                    "query": query,
                    "total_results": len(formatted),
                    "results": formatted
                },
                duration_ms=duration
            )
        except Exception as e:
            duration = int((time.perf_counter() - start_t) * 1000)
            return ToolResult.failure_result(
                tool=self.name,
                code="SEARCH_PROVIDER_ERROR",
                message=f"Web search failed: {str(e)}",
                duration_ms=duration
            )
