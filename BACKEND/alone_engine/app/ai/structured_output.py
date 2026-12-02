"""
ALONE Structured Output Validator
=================================
Enforces strict schema validation on all LLM outputs before they can be routed or executed.
"""

import json
from typing import Dict, Any, Type, TypeVar, Optional
from pydantic import BaseModel, ValidationError
from app.utils.logger import get_logger

logger = get_logger("ai.structured_output")

T = TypeVar("T", bound=BaseModel)


class StructuredOutputValidator:
    """Validates and parses LLM responses into typed Pydantic models."""

    @staticmethod
    def validate_json(raw_text: str, model_class: Type[T]) -> Optional[T]:
        """Safely extracts JSON from raw text and validates against the schema."""
        cleaned = raw_text.strip()
        # Strip markdown fences if present
        if cleaned.startswith("```json"):
            cleaned = cleaned[7:]
        elif cleaned.startswith("```"):
            cleaned = cleaned[3:]
        if cleaned.endswith("```"):
            cleaned = cleaned[:-3]
        cleaned = cleaned.strip()

        try:
            parsed = json.loads(cleaned)
            return model_class.model_validate(parsed)
        except (json.JSONDecodeError, ValidationError) as e:
            logger.error(f"Structured output validation failed for {model_class.__name__}: {e}")
            return None


structured_output_validator = StructuredOutputValidator()
