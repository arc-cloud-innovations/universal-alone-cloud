"""
Stone Task Decomposer & Prompt Chaining
=======================================
Decomposes complex multi-part user goals into structured sub-tasks (Section 23).
"""

from typing import List, Dict, Any, Optional
import re


class TaskDecomposer:
    """Decomposes compound or multi-stage user prompts into ordered steps."""

    @classmethod
    def decompose(cls, text: str) -> List[Dict[str, Any]]:
        """
        Breaks down prompts with multiple clauses ('research X and explain Y', 'look at screen then click Z').
        """
        sub_tasks: List[Dict[str, Any]] = []
        lower = text.lower()

        # Split on coordinating conjunctions with action verbs
        parts = re.split(r"\s+(?:and then|then|and also|and)\s+", text, flags=re.IGNORECASE)

        if len(parts) > 1 and any(any(kw in p.lower() for kw in ["research", "explain", "open", "look", "compare", "write", "verify"]) for p in parts):
            for idx, part in enumerate(parts):
                clean_part = part.strip()
                if clean_part:
                    sub_tasks.append({
                        "step_number": idx + 1,
                        "description": clean_part,
                        "raw_clause": clean_part
                    })
        else:
            sub_tasks.append({
                "step_number": 1,
                "description": text.strip(),
                "raw_clause": text.strip()
            })

        return sub_tasks
