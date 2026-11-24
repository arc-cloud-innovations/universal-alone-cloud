"""ALONE Core Rules & Execution Policy Engine.
Defines explicit, deterministic rules for ALONE Unified Intelligence,
and calculates the active capabilities and route for any user task.
"""

from typing import Dict, Any, List, Optional
import re


# ---------------------------------------------------------------------------
# 1. ALONE UNIFIED INTELLIGENCE RULES
# ---------------------------------------------------------------------------
ALONE_RULES = {
    "alone": {
        "name": "ALONE Unified Intelligence Engine",
        "role": "Autonomous Cognitive Engine",
        "rules": [
            {
                "rule_id": "ALONE-R1",
                "name": "Universal Ingestion & Normalization",
                "description": "Every incoming task text must be parsed and normalized, stripping conversational wrappers and detecting true user intent."
            },
            {
                "rule_id": "ALONE-R2",
                "name": "Strict Entity Disambiguation",
                "description": "Never conflate specific sub-entities with generic parent categories."
            },
            {
                "rule_id": "ALONE-R3",
                "name": "Autonomous Execution & Verification",
                "description": "Execute requested actions or queries, verify outcomes, and deliver clear, structured, and factual results."
            }
        ]
    }
}
MODEL_RULES = ALONE_RULES

FEATURE_RULES = {
    "GENERAL_INTELLIGENCE": {
        "name": "General Intelligence",
        "rules": [
            {"rule_id": "GEN-R1", "name": "Direct Device Telemetry", "description": "Access device telemetry directly with O(1) latency."},
            {"rule_id": "GEN-R2", "name": "Factual Grounding", "description": "Synthesize verified knowledge accurately."}
        ]
    },
    "ADVANCED_PROGRAMMING_INTELLIGENCE": {
        "name": "Advanced Programming Intelligence",
        "rules": [
            {"rule_id": "PROG-R1", "name": "Syntax & Semantics", "description": "Ensure generated code is syntactically valid and modular."},
            {"rule_id": "PROG-R2", "name": "Defensive Implementation", "description": "Include robust input bounds checking."}
        ]
    },
    "DEVELOPMENT_PROMPT_INTELLIGENCE": {
        "name": "Development Prompt Intelligence",
        "rules": [
            {"rule_id": "DEV-R1", "name": "System Architecture Specification", "description": "Provide complete, actionable architectural context."}
        ]
    }
}


# ---------------------------------------------------------------------------
# 2. TASK TEXT UNDERSTANDING & ROUTING POLICY
# ---------------------------------------------------------------------------
class ModelRoutingPolicy:
    """Evaluates user task text and returns the active execution route."""

    @staticmethod
    def evaluate_task(task_input: str, device_context: Optional[Dict[str, Any]] = None) -> Dict[str, Any]:
        t = task_input.strip()
        t_lower = t.lower()

        is_dev_prompt = bool(re.search(
            r"\b(create|build|make|design|generate|implement)\s+(?:a\s+|an\s+|the\s+)?([a-zA-Z0-9\s_-]+?)\s+(?:using|in|with|for)\s+(flutter|react|next\.?js|vue|angular|android|ios|kotlin|swift|python|fastapi|django|flask|node|express|dart)",
            t_lower
        )) or any(w in t_lower for w in [
            "development prompt", "coding agent prompt", "prompt for cursor",
            "prompt for claude code", "prompt for antigravity", "prompt for copilot",
            "implementation prompt", "prompt to build", "prompt to create"
        ])

        is_programming = any(k in t_lower for k in [
            "debug", "fix error", "fix bug", "internal server error", "traceback",
            "stack trace", "syntaxerror", "typeerror", "exception", "refactor",
            "write code", "function", "class", "algorithm", "compile", "unit test",
            "sql query", "fastapi error", "gradle error", "crash"
        ]) or bool(re.search(r"(def\s+\w+\(|class\s+\w+|import\s+\w+|fun\s+\w+\(|val\s+\w+\s*:|function\s+\w+\()", t))

        is_device_fastpath = bool(re.search(r"\b(battery|battery level|charge|charging|status|open|launch|calculate|\d+\s*[\+\-\*\/]\s*\d+)\b", t_lower)) and not any(
            w in t_lower for w in ["what is", "who is", "explain", "how to", "tell me about", "company", "ceo"]
        )

        if is_dev_prompt:
            core_feature_key = "DEVELOPMENT_PROMPT_INTELLIGENCE"
            role = "ALONE Development Prompt Intelligence"
            action = "Generate development architecture and implementation plan"
        elif is_programming:
            core_feature_key = "ADVANCED_PROGRAMMING_INTELLIGENCE"
            role = "ALONE Programming Intelligence"
            action = "Analyze code requirements, generate solution, and verify syntax"
        elif is_device_fastpath:
            core_feature_key = "GENERAL_INTELLIGENCE"
            role = "ALONE Device Intelligence"
            action = "Inspect hardware telemetry and execute device command"
        else:
            core_feature_key = "GENERAL_INTELLIGENCE"
            role = "ALONE General Intelligence"
            action = "Synthesize knowledge and formulate response"

        return {
            "task": t,
            "starting_model": "alone",
            "starting_model_name": "ALONE Unified Intelligence",
            "starting_role": role,
            "active_core_feature": core_feature_key,
            "feature_name": FEATURE_RULES[core_feature_key]["name"],
            "execution_route": [{"step": 1, "action": action}],
            "applied_model_rules": ["ALONE-R1", "ALONE-R2", "ALONE-R3"],
            "applied_feature_rules": [r["rule_id"] for r in FEATURE_RULES[core_feature_key]["rules"]]
        }
