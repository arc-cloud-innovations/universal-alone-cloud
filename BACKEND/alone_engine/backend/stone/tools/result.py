"""Tool execution result models for Stone 2.0 (Section 20).

Strict result format contract:
- tool: str
- status: "success" | "failed"
- result: Optional[Any]
- error: Optional[Dict[str, Any]] (code, message)
- metadata: Dict[str, Any] (duration_ms, etc.)
"""
from typing import Optional, Dict, Any
from pydantic import BaseModel, Field


class ToolError(BaseModel):
    code: str
    message: str
    details: Optional[Dict[str, Any]] = None


class ToolResult(BaseModel):
    tool: str
    status: str = Field(..., description="'success' or 'failed'")
    result: Optional[Any] = None
    error: Optional[ToolError] = None
    metadata: Dict[str, Any] = Field(default_factory=dict)

    @classmethod
    def success_result(
        cls,
        tool: str,
        result: Any,
        duration_ms: int = 0,
        extra_metadata: Optional[Dict[str, Any]] = None
    ) -> "ToolResult":
        meta = {"duration_ms": duration_ms}
        if extra_metadata:
            meta.update(extra_metadata)
        return cls(
            tool=tool,
            status="success",
            result=result,
            error=None,
            metadata=meta
        )

    @classmethod
    def failure_result(
        cls,
        tool: str,
        code: str,
        message: str,
        details: Optional[Dict[str, Any]] = None,
        duration_ms: int = 0
    ) -> "ToolResult":
        return cls(
            tool=tool,
            status="failed",
            result=None,
            error=ToolError(code=code, message=message, details=details),
            metadata={"duration_ms": duration_ms}
        )
