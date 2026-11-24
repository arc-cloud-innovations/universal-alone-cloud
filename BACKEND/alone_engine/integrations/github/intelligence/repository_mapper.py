from typing import List, Dict, Any
from ..clients.github_rest_client import GitHubRestClient

class RepositoryMapper:
    """Maps the full directory structure and file tree without downloading git clones."""
    def __init__(self, rest_client: GitHubRestClient):
        self.client = rest_client

    async def map_tree(self, owner: str, repo: str, branch: str = "main") -> List[Dict[str, Any]]:
        # Fetch recursive git tree
        res = await self.client.get(f"repos/{owner}/{repo}/git/trees/{branch}?recursive=1")
        tree = res.get("tree", [])
        return [
            {
                "path": item["path"],
                "type": item["type"],
                "size": item.get("size", 0),
                "sha": item["sha"]
            }
            for item in tree if item["path"] not in [".git", "node_modules", "dist", "build"]
        ]
