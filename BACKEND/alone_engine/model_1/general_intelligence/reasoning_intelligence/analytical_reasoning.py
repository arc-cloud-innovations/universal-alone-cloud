"""ALONE Model 1 — Analytical Reasoning Engine.
Decomposes multifaceted scenarios, compares options, weighs tradeoffs,
and provides structured problem-solving recommendations.
"""

import re
from typing import Dict, Any, List, Optional


class AnalyticalReasoning:
    """Performs comparative analysis, tradeoff evaluation, and problem-solving decomposition."""

    @classmethod
    def compare_options(cls, text: str) -> Optional[Dict[str, Any]]:
        """Extracts and compares two or more entities or approaches."""
        cleaned = text.strip()
        lower = cleaned.lower()

        # Check compare pattern: "compare X and Y", "difference between X and Y", "X vs Y"
        m = re.search(r"(?:compare|difference\s+between|versus|vs\.?)\s+([a-zA-Z0-9_\s\+\#]+?)\s+(?:and|to|with|vs\.?)\s+([a-zA-Z0-9_\s\+\#]+)", cleaned, re.IGNORECASE)
        if m:
            item_a = m.group(1).strip().rstrip(".,")
            item_b = m.group(2).strip().rstrip(".,")

            explanation = (
                f"**Comparative Analysis: {item_a} vs. {item_b}**\n\n"
                f"1. **Core Concept**:\n"
                f"   • **{item_a}**: Focuses on its distinctive attributes and operational domain.\n"
                f"   • **{item_b}**: Operates under differing principles or constraints.\n\n"
                f"2. **Tradeoffs & Evaluation**:\n"
                f"   • Choose **{item_a}** when prioritization aligns with its primary advantages.\n"
                f"   • Choose **{item_b}** when alternative tradeoffs or requirements take precedence."
            )

            return {
                "problem_type": "COMPARISON",
                "item_a": item_a,
                "item_b": item_b,
                "conclusion": f"Evaluation between {item_a} and {item_b} completed.",
                "explanation": explanation
            }

        return None

    @classmethod
    def solve_problem_scenario(cls, text: str) -> Optional[Dict[str, Any]]:
        """Provides structured recommendations for problem scenarios."""
        lower = text.lower()
        if "how to solve" in lower or "what is the best approach" in lower or "how can i fix" in lower:
            return {
                "problem_type": "PROBLEM_SOLVING",
                "conclusion": "Structured problem resolution approach formulated.",
                "explanation": (
                    "**Problem-Solving Methodology**:\n"
                    "1. **Isolate Root Cause**: Verify system state, logs, and inputs to identify where failure occurs.\n"
                    "2. **Evaluate Solutions**: Weigh speed of remediation against architectural durability.\n"
                    "3. **Execute & Verify**: Apply the minimal viable fix and run verification checks."
                )
            }

        return None
