"""
Stone User Constraint Parser & Response Specification
======================================================
Parses explicit user instructions into structured constraints and response specifications (Sections 18, 19).
"""

from typing import Dict, Any, Tuple
import re
from backend.stone.prompting.schemas import ResponseSpecification


class ConstraintParser:
    """Extracts explicit user constraints from natural language prompts."""

    @classmethod
    def parse_constraints(cls, text: str, detected_language: str = "English") -> Tuple[Dict[str, Any], ResponseSpecification]:
        """
        Parses explicit instructions such as 'short answer', 'in a table', 'no technical words', 'give code'.
        Returns:
            (constraints: dict, response_spec: ResponseSpecification)
        """
        lower = text.lower()
        constraints: Dict[str, Any] = {}

        # 1. Verbosity
        verbosity = "normal"
        if any(kw in lower for kw in ["short answer", "briefly", "in short", "tldr", "one sentence"]):
            verbosity = "minimal"
        elif any(kw in lower for kw in ["detailed", "deeply", "in-depth", "comprehensive", "explain fully"]):
            verbosity = "detailed"
        constraints["verbosity"] = verbosity

        # 2. Format
        fmt = "text"
        if "table" in lower or "in a table" in lower or "tabular" in lower:
            fmt = "table"
        elif "bullet" in lower or "bullet points" in lower or "list" in lower:
            fmt = "bullet_list"
        elif "json" in lower:
            fmt = "json"
        constraints["format"] = fmt

        # 3. Code requirement
        include_code = any(kw in lower for kw in [
            "give code", "only code", "write code", "code example", "code examples",
            "with code", "code snippet", "implementation", "in kotlin", "in python",
            "kotlin", "python", "fix this code", "fix error", "fix this kotlin error"
        ]) or ("fix" in lower and "error" in lower)
        constraints["include_code"] = include_code

        # 4. Citations & Sources
        include_sources = any(kw in lower for kw in ["sources", "reliable sources", "official sources", "citations"])
        constraints["include_sources"] = include_sources

        # 5. Technical Level & Audience
        tech_level = "general"
        if "like i'm a beginner" in lower or "like i'm 5" in lower or "simple terms" in lower or "no technical words" in lower:
            tech_level = "beginner"
        elif "expert" in lower or "advanced" in lower or "architecture" in lower:
            tech_level = "expert"
        constraints["technical_level"] = tech_level

        # Construct ResponseSpecification
        spec = ResponseSpecification(
            language=detected_language,
            tone="direct and helpful",
            verbosity=verbosity,
            format=fmt,
            structure="structured" if verbosity == "detailed" else "concise",
            include_examples="examples" in lower or "use examples" in lower,
            include_sources=include_sources,
            include_citations=include_sources or ("citations" in lower),
            include_code=include_code,
            include_steps="step by step" in lower,
            include_summary="summary" in lower,
            technical_level=tech_level,
            audience="beginner" if tech_level == "beginner" else "developer"
        )

        return constraints, spec
