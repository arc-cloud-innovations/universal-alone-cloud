"""Strict Schema Validator for Stone 2.0 (Sections 33, 34).

Validates arguments against JSON schema without external heavy dependencies.
Supports:
- required properties check
- type enforcement (string, integer, number, boolean, array, object)
- additionalProperties constraint
- one-time automatic type coercion / repair for minor serialization artifacts
"""
from typing import Dict, Any, Tuple, Optional, List


class ToolValidator:
    """Validates tool arguments against strict JSON schema."""

    @classmethod
    def validate(
        cls,
        schema: Dict[str, Any],
        arguments: Dict[str, Any],
        allow_repair: bool = True
    ) -> Tuple[bool, Optional[Dict[str, Any]], Optional[str]]:
        """Validates arguments against input schema.

        Returns: (is_valid: bool, repaired_arguments: Optional[Dict], error_message: Optional[str])
        """
        if not isinstance(arguments, dict):
            return False, None, f"Arguments must be a JSON object (dict), got {type(arguments).__name__}"

        properties = schema.get("properties", {})
        required = schema.get("required", [])
        additional_allowed = schema.get("additionalProperties", True)

        repaired = dict(arguments)

        # 1. Required fields check
        missing = [f for f in required if f not in arguments or arguments[f] is None]
        if missing:
            return False, None, f"Missing required parameter(s): {', '.join(missing)}"

        # 2. Check for disallowed additional properties
        if additional_allowed is False:
            disallowed = [k for k in arguments if k not in properties]
            if disallowed:
                return False, None, f"Disallowed additional argument(s): {', '.join(disallowed)}"

        # 3. Type check & optional repair
        for prop_name, prop_spec in properties.items():
            if prop_name not in arguments:
                continue

            val = arguments[prop_name]
            expected_type = prop_spec.get("type")
            if not expected_type or val is None:
                continue

            is_valid, coerced_val = cls._check_and_coerce_type(val, expected_type, allow_repair)
            if not is_valid:
                return False, None, f"Invalid type for '{prop_name}': expected {expected_type}, got {type(val).__name__}"
            repaired[prop_name] = coerced_val

        return True, repaired, None

    @classmethod
    def _check_and_coerce_type(
        cls,
        val: Any,
        expected_type: str,
        allow_repair: bool
    ) -> Tuple[bool, Any]:
        """Checks value type and optionally repairs stringified numbers/booleans."""
        if expected_type == "string":
            if isinstance(val, str):
                return True, val
            if allow_repair and isinstance(val, (int, float, bool)):
                return True, str(val)
            return False, val

        if expected_type == "integer":
            if isinstance(val, int) and not isinstance(val, bool):
                return True, val
            if allow_repair and isinstance(val, str):
                try:
                    return True, int(val.strip())
                except ValueError:
                    return False, val
            return False, val

        if expected_type == "number":
            if isinstance(val, (int, float)) and not isinstance(val, bool):
                return True, float(val)
            if allow_repair and isinstance(val, str):
                try:
                    return True, float(val.strip())
                except ValueError:
                    return False, val
            return False, val

        if expected_type == "boolean":
            if isinstance(val, bool):
                return True, val
            if allow_repair and isinstance(val, str):
                lower = val.strip().lower()
                if lower in ("true", "1", "yes"):
                    return True, True
                if lower in ("false", "0", "no"):
                    return True, False
            return False, val

        if expected_type == "array":
            if isinstance(val, list):
                return True, val
            return False, val

        if expected_type == "object":
            if isinstance(val, dict):
                return True, val
            return False, val

        return True, val
