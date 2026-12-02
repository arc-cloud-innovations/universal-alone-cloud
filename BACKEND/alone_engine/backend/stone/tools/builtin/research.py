"""Deep Research Tool for Stone 2.0 (Section 7).

Invokes the full Stone Research Core 1.0 & 1.1 pipeline:
- Iterative research planning
- Source evaluation & ranking
- Claim graph & contradiction analysis
- Evidentiary citation synthesis
"""
import time
from typing import Dict, Any, Optional
from backend.stone.tools.base import StoneTool
from backend.stone.tools.result import ToolResult
from backend.stone.tools.schemas import ToolPermissionLevel, ActionImpact
from backend.stone.core.research_engine import StoneResearchEngine


class DeepResearchTool(StoneTool):
    """Deep multi-source verified research tool reusing Stone Research Core."""

    name = "research.deep"
    description = "Perform comprehensive multi-source deep research with evidence verification, claim synthesis, and citations."
    input_schema = {
        "type": "object",
        "properties": {
            "question": {
                "type": "string",
                "description": "The complex research query or subject to investigate"
            },
            "depth": {
                "type": "string",
                "description": "Research depth: 'quick', 'standard', or 'deep'",
                "default": "standard"
            },
            "conversation_id": {
                "type": "string",
                "description": "Optional conversation identifier for research memory continuity"
            }
        },
        "required": ["question"],
        "additionalProperties": False
    }
    output_schema = {
        "type": "object",
        "properties": {
            "research_id": {"type": "string"},
            "answer": {"type": "string"},
            "confidence": {"type": "string"},
            "summary": {"type": "string"},
            "claims": {"type": "array"},
            "sources": {"type": "array"},
            "citations": {"type": "array"}
        }
    }
    permission_level = ToolPermissionLevel.READ_ONLY
    impact = ActionImpact.SAFE
    requires_confirmation = False

    def __init__(self, engine: Optional[StoneResearchEngine] = None):
        self.engine = engine or StoneResearchEngine()

    async def execute(self, arguments: Dict[str, Any], context: Optional[Any] = None) -> ToolResult:
        start_t = time.perf_counter()
        question = arguments.get("question", "").strip()
        depth = arguments.get("depth", "standard")
        conversation_id = arguments.get("conversation_id", "default")

        if not question:
            duration = int((time.perf_counter() - start_t) * 1000)
            return ToolResult.failure_result(
                tool=self.name,
                code="EMPTY_QUESTION",
                message="Research question cannot be empty",
                duration_ms=duration
            )

        try:
            response = await self.engine.research(
                question=question,
                conversation_id=conversation_id,
                depth=depth
            )

            result_data = {
                "research_id": response.research_id,
                "answer": response.answer,
                "confidence": response.confidence.value if hasattr(response.confidence, "value") else str(response.confidence),
                "summary": getattr(response, "research_summary", getattr(response, "summary", {})),
                "claims": [c.model_dump() if hasattr(c, "model_dump") else c for c in response.claims],
                "sources": [s.model_dump() if hasattr(s, "model_dump") else s for s in response.sources],
                "citations": [cit.model_dump() if hasattr(cit, "model_dump") else cit for cit in response.citations],
                "iterations": response.iterations
            }

            duration = int((time.perf_counter() - start_t) * 1000)
            return ToolResult.success_result(
                tool=self.name,
                result=result_data,
                duration_ms=duration
            )
        except Exception as e:
            duration = int((time.perf_counter() - start_t) * 1000)
            return ToolResult.failure_result(
                tool=self.name,
                code="RESEARCH_CORE_ERROR",
                message=f"Deep research execution failed: {str(e)}",
                duration_ms=duration
            )
