"""ALONE Model 1 — Mathematical Reasoning Engine.
Solves arithmetic, percentages, ratios, and word problems using deterministic calculations
paired with structured natural-language explanations.
"""

import re
import ast
import operator
from typing import Dict, Any, List, Optional, Tuple


class MathematicalReasoning:
    """Performs deterministic calculations and generates structured math explanations."""

    # Allowed safe operators for deterministic AST evaluation
    SAFE_OPERATORS = {
        ast.Add: operator.add,
        ast.Sub: operator.sub,
        ast.Mult: operator.mul,
        ast.Div: operator.truediv,
        ast.Pow: operator.pow,
        ast.USub: operator.neg,
        ast.UAdd: operator.pos
    }

    @classmethod
    def safe_eval(cls, expr: str) -> Optional[float]:
        """Safely evaluates an arithmetic expression using the Python AST."""
        try:
            clean_expr = expr.replace("x", "*").replace("X", "*").replace("^", "**").strip()
            node = ast.parse(clean_expr, mode="eval")

            def _eval_node(n):
                if isinstance(n, ast.Expression):
                    return _eval_node(n.body)
                elif isinstance(n, ast.Constant):
                    return n.value
                elif isinstance(n, ast.BinOp):
                    op_type = type(n.op)
                    if op_type in cls.SAFE_OPERATORS:
                        left = _eval_node(n.left)
                        right = _eval_node(n.right)
                        return cls.SAFE_OPERATORS[op_type](left, right)
                elif isinstance(n, ast.UnaryOp):
                    op_type = type(n.op)
                    if op_type in cls.SAFE_OPERATORS:
                        operand = _eval_node(n.operand)
                        return cls.SAFE_OPERATORS[op_type](operand)
                raise ValueError(f"Unsupported AST node: {type(n)}")

            val = _eval_node(node)
            return float(val) if val is not None else None
        except Exception:
            return None

    @classmethod
    def solve_word_problem(cls, text: str) -> Optional[Dict[str, Any]]:
        """Parses budget and word-problem patterns deterministically."""
        cleaned = text.strip()
        lower = cleaned.lower()

        # 1. Budget Expense / Remaining pattern:
        # e.g., "I have ₹10,000. I spent ₹2,500 on software and ₹1,500 on hosting. How much remains..."
        budget_match = re.search(r"(?:have|started\s+with|budget\s+of|initial\s+amount\s+of)\s*(?:[₹$€£]\s*)?(\d+(?:,\d+)*(?:\.\d+)?)", cleaned, re.IGNORECASE)
        if budget_match and ("spent" in lower or "cost" in lower or "remains" in lower or "remaining" in lower):
            initial = float(budget_match.group(1).replace(",", ""))
            spent_section = cleaned[budget_match.end():]
            
            # Find all currency or numbers after "spent"
            expense_matches = re.findall(r"(?:[₹$€£]\s*)?(\d+(?:,\d+)*(?:\.\d+)?)\s*(?:on\s+([a-zA-Z0-9_\s]+?))?(?=[,.;]|\s+and\b|\s+how\b|$)", spent_section, re.IGNORECASE)
            
            expenses = []
            total_spent = 0.0
            currency_symbol = "₹" if "₹" in text else ("$" if "$" in text else "")

            for amt_str, cat in expense_matches:
                if not amt_str or not amt_str.strip():
                    continue
                amt = float(amt_str.replace(",", ""))
                if amt != initial and amt > 0:
                    category = cat.strip() if cat else "item"
                    expenses.append({"amount": amt, "category": category})
                    total_spent += amt

            if expenses:
                remaining = initial - total_spent

                def fmt(num):
                    return f"{int(num):,}" if num.is_integer() else f"{num:,.2f}"

                explanation = (
                    f"You started with {currency_symbol}{fmt(initial)}. "
                    f"Your total expenses are {currency_symbol}{fmt(total_spent)}, "
                    f"so you have {currency_symbol}{fmt(remaining)} remaining."
                )

                return {
                    "problem_type": "BUDGET_REMAINDER",
                    "initial_amount": initial,
                    "expenses": expenses,
                    "total_spent": total_spent,
                    "result": remaining,
                    "explanation": explanation,
                    "is_deterministic": True
                }

        # 2. Percentage calculation: "What is X% of Y" or "X percent of Y"
        pct_match = re.search(r"(\d+(?:\.\d+)?)\s*(?:%|percent)\s+of\s+(?:[₹$€£]\s*)?([\d,]+(?:\.\d+)?)", cleaned, re.IGNORECASE)
        if pct_match:
            pct = float(pct_match.group(1))
            total = float(pct_match.group(2).replace(",", ""))
            calc = (pct / 100.0) * total
            res_str = f"{int(calc)}" if calc.is_integer() else f"{calc:g}"
            return {
                "problem_type": "PERCENTAGE",
                "percentage": pct,
                "base": total,
                "result": calc,
                "explanation": f"{pct:g}% of {total:g} is **{res_str}**.",
                "is_deterministic": True
            }

        # 3. Ratio calculation: "ratio of X to Y" or "ratio X:Y"
        ratio_match = re.search(r"ratio\s+(?:of\s+)?(\d+(?:\.\d+)?)\s*(?::|to)\s*(\d+(?:\.\d+)?)", cleaned, re.IGNORECASE)
        if ratio_match:
            r1 = float(ratio_match.group(1))
            r2 = float(ratio_match.group(2))
            val = r1 / r2 if r2 != 0 else 0
            return {
                "problem_type": "RATIO",
                "ratio": (r1, r2),
                "result": val,
                "explanation": f"The ratio {r1:g} : {r2:g} simplifies to approximately **{val:.4g}** (or {r1:g}/{r2:g}).",
                "is_deterministic": True
            }

        # 4. Direct Arithmetic Expression: "500 * 25" or "125 + 375" or "calculate 450 / 9"
        expr_match = re.search(r"(\d+(?:\.\d+)?)\s*([\+\-\*\/xX\^])\s*(\d+(?:\.\d+)?)", cleaned)
        if expr_match:
            op_sym = expr_match.group(2).lower()
            if op_sym == "x":
                op_sym = "*"
            expr_str = f"{expr_match.group(1)} {op_sym} {expr_match.group(3)}"
            res = cls.safe_eval(expr_str)
            if res is not None:
                res_formatted = int(res) if res.is_integer() else round(res, 4)
                return {
                    "problem_type": "ARITHMETIC",
                    "expression": expr_str,
                    "result": res_formatted,
                    "explanation": f"Calculation: {expr_match.group(1)} {expr_match.group(2)} {expr_match.group(3)} = **{res_formatted}**",
                    "is_deterministic": True
                }

        return None
