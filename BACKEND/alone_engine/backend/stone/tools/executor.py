"""Tool Executor for Stone 2.0 (Sections 18, 19, 20).

Responsibilities:
1. Validate tool existence in registry.
2. Validate arguments strictly against JSON schema.
3. Check permissions and confirmation requirements.
4. Execute with timeout and error handling.
5. Capture execution duration in milliseconds.
6. Return structured ToolResult conforming to Section 20.
"""
import asyncio
import time
from typing import Dict, Any, Optional, List, Tuple
from backend.stone.tools.registry import StoneToolRegistry, default_registry
from backend.stone.tools.permissions import ToolPermissionManager
from backend.stone.tools.result import ToolResult
from backend.stone.tools.schemas import ActionImpact


class ToolExecutor:
    """Executes registered tools with strict schema, permission, and timeout validation."""

    def __init__(
        self,
        registry: Optional[StoneToolRegistry] = None,
        permission_manager: Optional[ToolPermissionManager] = None,
        default_timeout_sec: float = 20.0
    ):
        self.registry = registry or default_registry
        self.permission_manager = permission_manager or ToolPermissionManager()
        self.default_timeout_sec = default_timeout_sec

    async def execute(
        self,
        tool_name: str,
        arguments: Dict[str, Any],
        context: Optional[Any] = None,
        timeout_override: Optional[float] = None
    ) -> ToolResult:
        """Executes a single tool call through the complete validation pipeline."""
        start_t = time.perf_counter()

        # 1. Tool existence check
        tool = self.registry.get(tool_name)
        if not tool:
            duration = int((time.perf_counter() - start_t) * 1000)
            return ToolResult.failure_result(
                tool=tool_name,
                code="TOOL_NOT_FOUND",
                message=f"Tool '{tool_name}' does not exist in registry",
                duration_ms=duration
            )

        # 2. Argument validation against schema
        is_valid, repaired_args, val_err = self.registry.validate(tool_name, arguments)
        if not is_valid:
            duration = int((time.perf_counter() - start_t) * 1000)
            return ToolResult.failure_result(
                tool=tool_name,
                code="INVALID_ARGUMENTS",
                message=f"Schema validation failed: {val_err}",
                duration_ms=duration
            )
        args_to_use = repaired_args or arguments

        # 3. Permission check
        permitted, perm_err = self.permission_manager.is_permitted(tool)
        if not permitted:
            duration = int((time.perf_counter() - start_t) * 1000)
            return ToolResult.failure_result(
                tool=tool_name,
                code="PERMISSION_DENIED",
                message=f"Permission check failed: {perm_err}",
                duration_ms=duration
            )

        # 4. Check confirmation policy
        if self.permission_manager.requires_confirmation(tool, args_to_use):
            # If user hasn't explicitly authorized this execution step
            if not getattr(context, "is_confirmed", False):
                duration = int((time.perf_counter() - start_t) * 1000)
                return ToolResult.failure_result(
                    tool=tool_name,
                    code="CONFIRMATION_REQUIRED",
                    message=f"Action '{tool_name}' requires explicit user confirmation before execution",
                    details={"arguments": args_to_use, "impact": tool.impact.value if hasattr(tool.impact, "value") else str(tool.impact)},
                    duration_ms=duration
                )

        # 5. Execution with timeout protection
        timeout = timeout_override or (60.0 if "research" in tool_name else self.default_timeout_sec)
        try:
            result = await asyncio.wait_for(
                tool.execute(args_to_use, context=context),
                timeout=timeout
            )
            return result
        except asyncio.TimeoutError:
            duration = int((time.perf_counter() - start_t) * 1000)
            return ToolResult.failure_result(
                tool=tool_name,
                code="TIMEOUT",
                message=f"Tool '{tool_name}' timed out after {timeout} seconds",
                duration_ms=duration
            )
        except Exception as e:
            duration = int((time.perf_counter() - start_t) * 1000)
            return ToolResult.failure_result(
                tool=tool_name,
                code="EXECUTION_ERROR",
                message=f"Tool execution encountered an unexpected error: {str(e)}",
                duration_ms=duration
            )

    async def execute_concurrent(
        self,
        tool_calls: List[Tuple[str, Dict[str, Any]]],
        context: Optional[Any] = None
    ) -> List[ToolResult]:
        """Executes multiple independent, read-only tools concurrently (Section 18)."""
        tasks = []
        for name, args in tool_calls:
            tasks.append(self.execute(name, args, context=context))
        return await asyncio.gather(*tasks)
