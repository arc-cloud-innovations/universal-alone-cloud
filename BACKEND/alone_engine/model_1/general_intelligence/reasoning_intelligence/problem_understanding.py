"""ALONE Model 1 — Problem Understanding Engine.
Parses complex problem statements, extracts numbers, constraints, goals, and sub-questions.
"""

import re
from typing import Dict, Any, List, Optional


class ProblemUnderstanding:
    """Extracts problem specifications, numerical parameters, conditions, and goals."""

    @classmethod
    def analyze_problem(cls, text: str) -> Dict[str, Any]:
        """Analyzes a problem text and decomposes its elements."""
        cleaned = text.strip()
        lower = cleaned.lower()

        # 1. Identify numbers and currency values
        # Match ₹10,000 or $50 or 500 or 25% or 3/4
        numbers = []
        num_matches = re.findall(r"(?:[₹$€£]\s*)?(\d+(?:,\d+)*(?:\.\d+)?)%?", cleaned)
        for nm in num_matches:
            val_str = nm.replace(",", "")
            try:
                numbers.append(float(val_str) if "." in val_str else int(val_str))
            except ValueError:
                pass

        # 2. Identify Problem Category
        category = "GENERAL_REASONING"
        if bool(re.search(r"(\+|\-|\*|\/|\^|calculate|sum|multiply|divide|percentage|ratio|spent|remaining|cost|price|balance)", lower)):
            category = "MATHEMATICAL"
        elif bool(re.search(r"(all .* are|no .* are|if .* then|syllogism|cause and effect|contradiction|logical)", lower)):
            category = "LOGICAL"
        elif bool(re.search(r"(compare|difference between|pros and cons|which is better|alternative)", lower)):
            category = "ANALYTICAL"

        # 3. Detect Multi-Part Questions
        sub_questions = []
        # Split on sentence terminals or coordinating conjunctions like "and can you explain"
        parts = re.split(r"(?<=[?.;])\s+|\s+and\s+(?=can you|how|why|what)", cleaned)
        for p in parts:
            p_clean = p.strip()
            if p_clean and (p_clean.endswith("?") or len(p_clean.split()) >= 3):
                sub_questions.append(p_clean)

        is_multi_part = len(sub_questions) > 1

        # 4. Extract Constraints & Conditions
        conditions = []
        if "if " in lower:
            cond_m = re.findall(r"if\s+([^,.;]+)", cleaned, re.IGNORECASE)
            conditions.extend(cond_m)

        return {
            "problem_text": cleaned,
            "category": category,
            "extracted_numbers": numbers,
            "is_multi_part": is_multi_part,
            "sub_questions": sub_questions if is_multi_part else [cleaned],
            "conditions": conditions,
            "has_sufficient_info": len(numbers) >= 1 or category in ["LOGICAL", "ANALYTICAL"]
        }

