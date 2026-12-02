from typing import Dict, Any, List
from app.tools.base import Tool
from app.agents.base_agent import BaseAgent
from app.system.system_context import Capability


class SearchFilesTool(Tool):
    @property
    def name(self) -> str:
        return "search_files"

    @property
    def description(self) -> str:
        return "Searches for files or directories by name matching a query string."

    @property
    def parameters(self) -> Dict[str, Any]:
        return {
            "type": "object",
            "properties": {
                "query": {"type": "string", "description": "Filename or pattern to match."},
                "root_dir": {"type": "string", "description": "Starting directory for the search (default '.')."}
            },
            "required": ["query"]
        }

    @property
    def required_capabilities(self) -> List[str]:
        return [Capability.FILESYSTEM.value]

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        query = kwargs.get("query", "")
        root_dir = kwargs.get("root_dir", ".")
        if not query:
            return {"success": False, "message": "Search query cannot be empty."}

        res = agent.execute_tool("search_files", {"query": query, "root_dir": root_dir})
        files = res.get("files", [])
        if not files:
            return {"success": True, "count": 0, "files": [], "message": f"No files matching '{query}' found."}
        
        sample = "\n".join([f"- {f['name']} ({f['path']})" for f in files[:5]])
        return {
            "success": True,
            "count": len(files),
            "files": files,
            "message": f"Found {len(files)} files matching '{query}':\n{sample}"
        }
