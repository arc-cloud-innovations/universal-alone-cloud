"""Deterministic Safe Calculator Tool for Stone 2.0 (Section 9, 45).

Uses Python Abstract Syntax Tree (ast) for safe, strictly sandboxed math evaluation.
Never uses unsafe eval() or exec().
Handles standard arithmetic, functions (abs, round, min, max, pow), and percentage syntax.
"""
import ast
import math
import re
import time
from typing import Dict, Any, Optional
from backend.stone.tools.base import StoneTool
from backend.stone.tools.result import ToolResult
from backend.stone.tools.schemas import ToolPermissionLevel, ActionImpact


class SafeMathEvaluator(ast.NodeVisitor):
    """Safely evaluates an AST expression with only mathematical nodes."""

    ALLOWED_OPERATORS = {
        ast.Add: lambda a, b: a + b,
        ast.Sub: lambda a, b: a - b,
        ast.Mult: lambda a, b: a * b,
        ast.Div: lambda a, b: a / b if b != 0 else float("inf"),
        ast.FloorDiv: lambda a, b: a // b if b != 0 else float("inf"),
        ast.Mod: lambda a, b: a % b if b != 0 else float("inf"),
        ast.Pow: lambda a, b: a ** b if abs(b) < 1000 else float("inf"),
        ast.USub: lambda a: -a,
        ast.UAdd: lambda a: +a,
    }

    ALLOWED_FUNCTIONS = {
        "abs": abs,
        "round": round,
        "min": min,
        "max": max,
        "sqrt": math.sqrt,
        "pow": math.pow,
        "floor": math.floor,
        "ceil": math.ceil,
    }

    def visit(self, node):
        if isinstance(node, ast.Expression):
            return self.visit(node.body)
        elif isinstance(node, ast.Constant):
            if isinstance(node.value, (int, float)):
                return node.value
            raise ValueError(f"Disallowed constant: {node.value}")
        elif isinstance(node, ast.BinOp):
            left = self.visit(node.left)
            right = self.visit(node.right)
            op_type = type(node.op)
            if op_type in self.ALLOWED_OPERATORS:
                return self.ALLOWED_OPERATORS[op_type](left, right)
            raise ValueError(f"Disallowed binary operator: {op_type.__name__}")
        elif isinstance(node, ast.UnaryOp):
            operand = self.visit(node.operand)
            op_type = type(node.op)
            if op_type in self.ALLOWED_OPERATORS:
                return self.ALLOWED_OPERATORS[op_type](operand)
            raise ValueError(f"Disallowed unary operator: {op_type.__name__}")
        elif isinstance(node, ast.Call):
            if isinstance(node.func, ast.Name) and node.func.id in self.ALLOWED_FUNCTIONS:
                args = [self.visit(a) for a in node.args]
                return self.ALLOWED_FUNCTIONS[node.func.id](*args)
            raise ValueError(f"Disallowed function call")
        else:
            raise ValueError(f"Disallowed syntax node: {type(node).__name__}")


class CalculatorTool(StoneTool):
    """Deterministic mathematical computation tool."""

    name = "calculator"
    description = "Perform precise deterministic mathematical calculations and percentage arithmetic."
    input_schema = {
        "type": "object",
        "properties": {
            "expression": {
                "type": "string",
                "description": "Mathematical expression (e.g. '(480000 * 0.25)', '25% of 480000', '20% of 500')"
            }
        },
        "required": ["expression"],
        "additionalProperties": False
    }
    output_schema = {
        "type": "object",
        "properties": {
            "expression": {"type": "string"},
            "result": {"type": "number"},
            "formatted": {"type": "string"}
        }
    }
    permission_level = ToolPermissionLevel.READ_ONLY
    impact = ActionImpact.SAFE
    requires_confirmation = False

    def _normalize_expression(self, expr: str) -> str:
        """Translates natural language percentage phrases into mathematical syntax."""
        cleaned = expr.strip()
        # Handle "X% of Y" -> (Y * (X / 100))
        pct_match = re.search(r"([\d\.,]+)\s*%\s*(?:of|\*)\s*([\d\.,]+)", cleaned, re.IGNORECASE)
        if pct_match:
            pct_val = pct_match.group(1).replace(",", "")
            total_val = pct_match.group(2).replace(",", "")
            return f"({total_val} * ({pct_val} / 100))"

        # Handle simple commas in numbers e.g. 4,80,000 or 120,000
        cleaned = re.sub(r"(?<=\d),(?=\d)", "", cleaned)
        # Handle trailing % e.g. 25% -> (25 / 100)
        cleaned = re.sub(r"([\d\.]+)\s*%", r"(\1 / 100)", cleaned)
        # Replace common words
        cleaned = re.sub(r"\bx\b", "*", cleaned, flags=re.IGNORECASE)
        return cleaned

    async def execute(self, arguments: Dict[str, Any], context: Optional[Any] = None) -> ToolResult:
        start_t = time.perf_counter()
        raw_expr = arguments.get("expression", "")

        try:
            normalized = self._normalize_expression(raw_expr)
            parsed_ast = ast.parse(normalized, mode="eval")
            evaluator = SafeMathEvaluator()
            val = evaluator.visit(parsed_ast)

            if isinstance(val, float) and val.is_integer():
                val = int(val)

            duration = int((time.perf_counter() - start_t) * 1000)
            return ToolResult.success_result(
                tool=self.name,
                result={
                    "expression": raw_expr,
                    "normalized_expression": normalized,
                    "result": val,
                    "formatted": f"{val:,}" if isinstance(val, (int, float)) else str(val)
                },
                duration_ms=duration
            )
        except Exception as e:
            duration = int((time.perf_counter() - start_t) * 1000)
            return ToolResult.failure_result(
                tool=self.name,
                code="CALCULATION_ERROR",
                message=f"Failed to calculate expression: {str(e)}",
                duration_ms=duration
            )
