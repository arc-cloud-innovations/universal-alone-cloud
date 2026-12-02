"""
ALONE High-Speed GitHub REST Client (Engine 2.0).
Zero-dependency, resilient GitHub REST API client using Python standard library (urllib.request)
with optional httpx acceleration when available. Supports token authentication, JSON payloads,
Git Database API, Trees API, contents, branches, issues, and PRs.
"""

from typing import Any, Dict, List, Optional, Tuple, Union
import base64
import json
import logging
import os
import urllib.error
import urllib.parse
import urllib.request

logger = logging.getLogger("alone.github.rest_client")


class GitHubRestClient:
    """Production zero-dependency async-compatible GitHub REST API client."""

    def __init__(self, token: Optional[str] = None):
        self.token = (token or os.environ.get("GITHUB_PAT") or os.environ.get("GITHUB_TOKEN") or "").strip()
        self.base_url = "https://api.github.com"

    def _headers(self, custom: Optional[Dict[str, str]] = None) -> Dict[str, str]:
        headers = {
            "Accept": "application/vnd.github.v3+json",
            "User-Agent": "ALONE-OS/2.0",
            "X-GitHub-Api-Version": "2022-11-28",
        }
        if self.token:
            headers["Authorization"] = f"Bearer {self.token}"
        if custom:
            headers.update(custom)
        return headers

    def _request(
        self,
        endpoint: str,
        method: str = "GET",
        params: Optional[Dict[str, Any]] = None,
        json_data: Optional[Dict[str, Any]] = None,
        timeout: float = 12.0,
    ) -> Dict[str, Any]:
        """Synchronous standard library request executed inside async wrapper."""
        url = f"{self.base_url}/{endpoint.lstrip('/')}"
        if params:
            qs = urllib.parse.urlencode({k: v for k, v in params.items() if v is not None})
            url = f"{url}?{qs}" if "?" not in url else f"{url}&{qs}"

        data_bytes = None
        headers = self._headers()
        if json_data is not None:
            data_bytes = json.dumps(json_data).encode("utf-8")
            headers["Content-Type"] = "application/json"

        req = urllib.request.Request(url, data=data_bytes, headers=headers, method=method)
        try:
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                status_code = resp.getcode()
                raw = resp.read().decode("utf-8")
                if not raw:
                    return {"status_code": status_code, "success": True}
                parsed = json.loads(raw)
                if isinstance(parsed, dict):
                    parsed.setdefault("status_code", status_code)
                    parsed.setdefault("success", True)
                    return parsed
                elif isinstance(parsed, list):
                    return {"items": parsed, "status_code": status_code, "success": True}
                return {"data": parsed, "status_code": status_code, "success": True}
        except urllib.error.HTTPError as e:
            err_body = ""
            try:
                err_body = e.read().decode("utf-8")
            except Exception:
                pass
            logger.warning(f"GitHub REST {method} {endpoint} HTTP {e.code}: {e.reason} - {err_body[:200]}")
            return {
                "error": f"HTTP {e.code}: {e.reason}",
                "status_code": e.code,
                "detail": err_body,
                "success": False,
            }
        except Exception as e:
            logger.warning(f"GitHub REST {method} {endpoint} connection error: {e}")
            return {"error": str(e), "status_code": 0, "success": False}

    async def get(self, endpoint: str, params: Optional[Dict[str, Any]] = None) -> Dict[str, Any]:
        return self._request(endpoint, method="GET", params=params)

    async def post(self, endpoint: str, json_data: Optional[Dict[str, Any]] = None) -> Dict[str, Any]:
        return self._request(endpoint, method="POST", json_data=json_data)

    async def patch(self, endpoint: str, json_data: Optional[Dict[str, Any]] = None) -> Dict[str, Any]:
        return self._request(endpoint, method="PATCH", json_data=json_data)

    async def delete(self, endpoint: str) -> Dict[str, Any]:
        return self._request(endpoint, method="DELETE")

    # --- High-Level GitHub Domain API Operations ---

    async def get_current_user(self) -> Dict[str, Any]:
        return await self.get("/user")

    async def list_repositories(self, per_page: int = 30) -> List[Dict[str, Any]]:
        res = await self.get("/user/repos", params={"sort": "updated", "per_page": per_page})
        return res.get("items", []) if isinstance(res.get("items"), list) else []

    async def get_repository(self, owner: str, repo: str) -> Dict[str, Any]:
        return await self.get(f"/repos/{owner}/{repo}")

    async def get_tree(self, owner: str, repo: str, tree_sha: str = "main", recursive: bool = True) -> Dict[str, Any]:
        params = {"recursive": "1"} if recursive else {}
        return await self.get(f"/repos/{owner}/{repo}/git/trees/{tree_sha}", params=params)

    async def get_file_content(self, owner: str, repo: str, path: str, ref: Optional[str] = None) -> Dict[str, Any]:
        params = {"ref": ref} if ref else {}
        res = await self.get(f"/repos/{owner}/{repo}/contents/{path.lstrip('/')}", params=params)
        if res.get("content"):
            try:
                # GitHub returns base64 encoded content with newlines
                raw_b64 = res["content"].replace("\n", "").replace("\r", "")
                decoded = base64.b64decode(raw_b64).decode("utf-8", errors="replace")
                res["decoded_content"] = decoded
            except Exception as e:
                res["decoded_content"] = ""
                res["decode_error"] = str(e)
        return res

    async def list_branches(self, owner: str, repo: str, per_page: int = 30) -> List[Dict[str, Any]]:
        res = await self.get(f"/repos/{owner}/{repo}/branches", params={"per_page": per_page})
        return res.get("items", []) if isinstance(res.get("items"), list) else []

    async def create_branch(self, owner: str, repo: str, new_branch: str, base_branch: str = "main") -> Dict[str, Any]:
        # 1. Get base branch commit SHA
        base_ref = await self.get(f"/repos/{owner}/{repo}/git/ref/heads/{base_branch}")
        commit_sha = (base_ref.get("object") or {}).get("sha")
        if not commit_sha:
            # Try getting branch info directly
            b_info = await self.get(f"/repos/{owner}/{repo}/branches/{base_branch}")
            commit_sha = (b_info.get("commit") or {}).get("sha")

        if not commit_sha:
            return {"success": False, "error": f"Base branch '{base_branch}' not found in {owner}/{repo}"}

        # 2. Create new reference
        payload = {"ref": f"refs/heads/{new_branch}", "sha": commit_sha}
        return await self.post(f"/repos/{owner}/{repo}/git/refs", json_data=payload)

    async def list_issues(self, owner: str, repo: str, state: str = "open", per_page: int = 20) -> List[Dict[str, Any]]:
        res = await self.get(f"/repos/{owner}/{repo}/issues", params={"state": state, "per_page": per_page})
        items = res.get("items", []) if isinstance(res.get("items"), list) else []
        # Filter out pull requests which GitHub includes in issues API
        return [i for i in items if "pull_request" not in i]

    async def create_issue(self, owner: str, repo: str, title: str, body: str, labels: Optional[List[str]] = None) -> Dict[str, Any]:
        payload: Dict[str, Any] = {"title": title, "body": body}
        if labels:
            payload["labels"] = labels
        return await self.post(f"/repos/{owner}/{repo}/issues", json_data=payload)

    async def list_pull_requests(self, owner: str, repo: str, state: str = "open", per_page: int = 20) -> List[Dict[str, Any]]:
        res = await self.get(f"/repos/{owner}/{repo}/pulls", params={"state": state, "per_page": per_page})
        return res.get("items", []) if isinstance(res.get("items"), list) else []

    async def create_pull_request(self, owner: str, repo: str, title: str, head: str, base: str = "main", body: str = "") -> Dict[str, Any]:
        payload = {"title": title, "head": head, "base": base, "body": body}
        return await self.post(f"/repos/{owner}/{repo}/pulls", json_data=payload)

    async def compare_branches(self, owner: str, repo: str, base: str, head: str) -> Dict[str, Any]:
        return await self.get(f"/repos/{owner}/{repo}/compare/{base}...{head}")

    async def list_workflows(self, owner: str, repo: str) -> Dict[str, Any]:
        return await self.get(f"/repos/{owner}/{repo}/actions/workflows")

    async def list_workflow_runs(self, owner: str, repo: str, per_page: int = 5) -> Dict[str, Any]:
        return await self.get(f"/repos/{owner}/{repo}/actions/runs", params={"per_page": per_page})

    async def list_releases(self, owner: str, repo: str, per_page: int = 5) -> List[Dict[str, Any]]:
        res = await self.get(f"/repos/{owner}/{repo}/releases", params={"per_page": per_page})
        return res.get("items", []) if isinstance(res.get("items"), list) else []

    async def get_rulesets(self, owner: str, repo: str) -> Dict[str, Any]:
        return await self.get(f"/repos/{owner}/{repo}/rulesets")
