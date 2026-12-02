"""ALONE Model 1 — Shared Response Formatter.
Standardizes response presentation, Markdown formatting, and output schema construction.
"""

import time
from typing import Optional, Dict, Any, List
from model_1.general_intelligence.data.response_schemas import (
    Model1Response, CapabilityType, ValidationResult, ReasoningTrace
)


class ResponseFormatter:
    """Formats raw capability outputs into structured, user-friendly responses."""

    @classmethod
    def format_response(
        cls,
        conversation_id: str,
        content: str,
        capability: CapabilityType,
        reasoning_trace: Optional[ReasoningTrace] = None,
        validation: Optional[ValidationResult] = None,
        latency_ms: float = 0.0,
        model_id: str = "alone-model-1-foundation",
        model_version: str = "1.0.0-basic",
        error: Optional[str] = None
    ) -> Model1Response:
        """Constructs a normalized Model1Response object."""
        clean_content = content.strip() if content else ""

        return Model1Response(
            conversation_id=conversation_id,
            model_id=model_id,
            model_version=model_version,
            capability=capability,
            content=clean_content,
            reasoning_trace=reasoning_trace,
            validation=validation or ValidationResult(),
            status="SUCCESS" if not error else "ERROR",
            latency_ms=round(latency_ms, 2),
            error=error
        )

    @classmethod
    def to_markdown_paragraphs(cls, items: List[str]) -> str:
        """Joins text blocks into Markdown paragraphs."""
        return "\n\n".join(item.strip() for item in items if item.strip())

    @classmethod
    def to_bullet_list(cls, items: List[str]) -> str:
        """Formats items as a bulleted Markdown list."""
        return "\n".join(f"• {item.strip()}" for item in items if item.strip())

