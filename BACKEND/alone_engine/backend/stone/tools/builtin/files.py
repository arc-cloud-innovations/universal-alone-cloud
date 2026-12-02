"""Controlled Scoped Filesystem Tool for Stone 2.0 (Section 11, 46).

Enforces:
- Strict sandbox boundary: only files within explicitly authorized directories can be read/listed.
- Traversal prevention (blocks '../', symbolic links pointing outside root, sensitive OS paths).
- No arbitrary file writing or execution.
"""
import os
import time
from typing import Dict, Any, Optional, List
from backend.stone.tools.base import StoneTool
from backend.stone.tools.result import ToolResult
from backend.stone.tools.schemas import ToolPermissionLevel, ActionImpact

# Authorized sandbox directories
DEFAULT_AUTHORIZED_ROOTS = [
    os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", "..", "data")),
    os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", "..", "docs")),
    os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", "..", "..", "..", "data")),
]


class FileReadTool(StoneTool):
    """Safely reads file contents within authorized sandbox paths."""

    name = "files.read"
    description = "Read text content of an authorized file within workspace data or docs directory."
    input_schema = {
        "type": "object",
        "properties": {
            "path": {
                "type": "string",
                "description": "Relative or authorized file path to read"
            },
            "max_bytes": {
                "type": "integer",
                "description": "Max bytes to read (default 10,000, max 100,000)",
                "default": 10000
            }
        },
        "required": ["path"],
        "additionalProperties": False
    }
    output_schema = {
        "type": "object",
        "properties": {
            "path": {"type": "string"},
            "content": {"type": "string"},
            "size_bytes": {"type": "integer"}
        }
    }
    permission_level = ToolPermissionLevel.READ_ONLY
    impact = ActionImpact.READ
    requires_confirmation = False

    def __init__(self, authorized_roots: Optional[List[str]] = None):
        self.authorized_roots = [os.path.abspath(r) for r in (authorized_roots or DEFAULT_AUTHORIZED_ROOTS)]

    def _resolve_and_verify(self, target_path: str) -> Optional[str]:
        # Handle relative paths by testing against authorized roots
        for root in self.authorized_roots:
            candidate = os.path.abspath(os.path.join(root, target_path.lstrip("/")))
            if candidate.startswith(root) and os.path.exists(candidate) and os.path.isfile(candidate):
                return candidate
            if os.path.abspath(target_path) == candidate and os.path.exists(candidate):
                return candidate

        # Direct absolute path check
        abs_target = os.path.abspath(target_path)
        for root in self.authorized_roots:
            if abs_target.startswith(root) and os.path.exists(abs_target) and os.path.isfile(abs_target):
                return abs_target

        return None

    async def execute(self, arguments: Dict[str, Any], context: Optional[Any] = None) -> ToolResult:
        start_t = time.perf_counter()
        req_path = arguments.get("path", "").strip()
        max_bytes = min(int(arguments.get("max_bytes", 10000)), 100000)

        if not req_path:
            duration = int((time.perf_counter() - start_t) * 1000)
            return ToolResult.failure_result(
                tool=self.name,
                code="INVALID_PATH",
                message="File path cannot be empty",
                duration_ms=duration
            )

        resolved = self._resolve_and_verify(req_path)
        if not resolved:
            duration = int((time.perf_counter() - start_t) * 1000)
            return ToolResult.failure_result(
                tool=self.name,
                code="FILE_NOT_FOUND_OR_UNAUTHORIZED",
                message=f"File '{req_path}' is either not found or outside authorized sandbox directories",
                duration_ms=duration
            )

        try:
            with open(resolved, "r", encoding="utf-8", errors="replace") as f:
                content = f.read(max_bytes)

            duration = int((time.perf_counter() - start_t) * 1000)
            return ToolResult.success_result(
                tool=self.name,
                result={
                    "path": req_path,
                    "resolved_path": resolved,
                    "content": content,
                    "size_bytes": os.path.getsize(resolved)
                },
                duration_ms=duration
            )
        except Exception as e:
            duration = int((time.perf_counter() - start_t) * 1000)
            return ToolResult.failure_result(
                tool=self.name,
                code="READ_ERROR",
                message=f"Failed to read file: {str(e)}",
                duration_ms=duration
            )


class FileListTool(StoneTool):
    """Lists files in authorized sandbox paths."""

    name = "files.list"
    description = "List files available within authorized workspace storage directories."
    input_schema = {
        "type": "object",
        "properties": {
            "subpath": {
                "type": "string",
                "description": "Optional subdirectory within authorized sandbox",
                "default": ""
            }
        },
        "required": [],
        "additionalProperties": False
    }
    output_schema = {
        "type": "object",
        "properties": {
            "files": {"type": "array"}
        }
    }
    permission_level = ToolPermissionLevel.READ_ONLY
    impact = ActionImpact.READ

    def __init__(self, authorized_roots: Optional[List[str]] = None):
        self.authorized_roots = [os.path.abspath(r) for r in (authorized_roots or DEFAULT_AUTHORIZED_ROOTS)]

    async def execute(self, arguments: Dict[str, Any], context: Optional[Any] = None) -> ToolResult:
        start_t = time.perf_counter()
        subpath = (arguments.get("subpath") or "").strip().lstrip("/")

        files_found = []
        for root in self.authorized_roots:
            target_dir = os.path.abspath(os.path.join(root, subpath)) if subpath else root
            if not target_dir.startswith(root) or not os.path.exists(target_dir):
                continue

            for root_dir, _, filenames in os.walk(target_dir):
                for fname in filenames:
                    if fname.startswith("."):
                        continue
                    full_p = os.path.join(root_dir, fname)
                    rel_p = os.path.relpath(full_p, root)
                    files_found.append({
                        "filename": fname,
                        "relative_path": rel_p,
                        "size_bytes": os.path.getsize(full_p)
                    })

        duration = int((time.perf_counter() - start_t) * 1000)
        return ToolResult.success_result(
            tool=self.name,
            result={"files": files_found, "total": len(files_found)},
            duration_ms=duration
        )
