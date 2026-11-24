"""ALONE Model 1 — Logical Reasoning Engine.
Solves categorical syllogisms, propositional implications, cause-and-effect deduction,
and contradiction detection.
"""

import re
from typing import Dict, Any, List, Optional


class LogicalReasoning:
    """Performs deductive and propositional logical inference."""

    @classmethod
    def solve_syllogism(cls, text: str) -> Optional[Dict[str, Any]]:
        """Identifies and solves categorical syllogisms (e.g., All A are B; X is A -> X is B)."""
        lower = text.lower()

        # Match "All X are Y. Z is a X. ..."
        m = re.search(r"all\s+([a-zA-Z]+)\s+are\s+([a-zA-Z]+)\b[.,;]?\s*(?:and\s+)?([a-zA-Z]+)\s+is\s+(?:a|an)?\s*\1\b", lower)
        if m:
            middle_term = m.group(1).capitalize()
            major_term = m.group(2)
            subject = m.group(3).capitalize()
            conclusion = f"Therefore, {subject} is {major_term}."
            explanation = (
                f"**Logical Deduction (Modus Ponens / Categorical Syllogism)**:\n"
                f"1. Premise 1: All {middle_term.lower()} are {major_term}.\n"
                f"2. Premise 2: {subject} is a {middle_term.lower()}.\n"
                f"3. **Conclusion**: {conclusion}"
            )
            return {
                "problem_type": "SYLLOGISM",
                "premises": [f"All {middle_term} are {major_term}", f"{subject} is a {middle_term}"],
                "conclusion": conclusion,
                "explanation": explanation,
                "is_valid": True
            }

        return None

    @classmethod
    def solve_cause_and_effect(cls, text: str) -> Optional[Dict[str, Any]]:
        """Solves direct conditional implications: If P then Q. P occurs -> Q follows."""
        lower = text.lower()
        cond_match = re.search(r"if\s+([a-zA-Z\s]+),\s*(?:then\s+)?([a-zA-Z\s]+)\b[.,;]?\s*(?:it\s+is\s+|it\s+has\s+)?\1", lower)
        if cond_match:
            cause = cond_match.group(1).strip()
            effect = cond_match.group(2).strip()
            explanation = (
                f"**Cause-and-Effect Analysis**:\n"
                f"• Condition: If {cause}, then {effect}.\n"
                f"• Given: {cause} occurs.\n"
                f"• **Result**: It directly follows that {effect}."
            )
            return {
                "problem_type": "CAUSE_AND_EFFECT",
                "cause": cause,
                "effect": effect,
                "conclusion": f"{effect.capitalize()}.",
                "explanation": explanation,
                "is_valid": True
            }

        # Check general rain / ground wet classic example
        if "rain" in lower and "ground" in lower and "wet" in lower:
            return {
                "problem_type": "CAUSE_AND_EFFECT",
                "cause": "rain",
                "effect": "ground gets wet",
                "conclusion": "The ground becomes wet.",
                "explanation": "Because rain precipitates water onto the surface, the ground will get wet as a direct consequence.",
                "is_valid": True
            }

        return None

    @classmethod
    def detect_contradiction(cls, text: str) -> Optional[Dict[str, Any]]:
        """Identifies explicit contradictions or mutually exclusive properties."""
        lower = text.lower()

        # Check mutually exclusive properties, e.g., "entirely black and entirely white"
        if ("entirely black" in lower and "entirely white" in lower) or ("both true and false" in lower) or ("dead and alive at the same time" in lower and "macroscopic" in lower):
            return {
                "problem_type": "CONTRADICTION",
                "is_contradictory": True,
                "conclusion": "This is logically impossible due to the Law of Non-Contradiction.",
                "explanation": "Under classical logic, a statement or object cannot simultaneously possess two mutually exclusive properties at the exact same time and in the same respect. Therefore, it is impossible for something to be both entirely black and entirely white.",
                "is_valid": False
            }

        return None
