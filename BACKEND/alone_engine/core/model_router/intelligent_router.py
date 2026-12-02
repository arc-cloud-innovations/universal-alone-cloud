"""Intelligent Mode Router for ALONE Dual Intelligence + Development Prompt Architecture.
Automatically classifies incoming requests into GENERAL, PROGRAMMING, DEVELOPMENT_PROMPT,
or MIXED without requiring manual mode switching from the user.
"""

from typing import Dict, Any, Optional
import re
from shared.programming.language_registry import LanguageDetector
from core.routing_rules.rule_engine import ModelRoutingPolicy, MODEL_RULES, FEATURE_RULES


class IntelligentRouter:
    """Classifies user requests across General, Programming, and Development Prompt capabilities."""

    @staticmethod
    def should_use_pipeline(query: str) -> bool:
        return True

    @staticmethod
    def classify_request(query: str, context: Optional[str] = None) -> Dict[str, Any]:
        q = query.strip()
        q_lower = q.lower()
        policy = ModelRoutingPolicy.evaluate_task(q)

        # 1. Check for Development Prompt Generation Triggers
        # e.g., "Create Welcome and Login Screens using Flutter", "Build a React dashboard", "Create a prompt to build..."
        is_build_request = bool(re.search(
            r"\b(create|build|make|design|generate|implement)\s+(?:a\s+|an\s+|the\s+)?([a-zA-Z0-9\s_-]+?)\s+(?:using|in|with|for)\s+(flutter|react|next\.?js|vue|angular|android|ios|kotlin|swift|python|fastapi|django|flask|node|express|dart)",
            q_lower
        ))
        is_prompt_directive = any(w in q_lower for w in [
            "development prompt", "coding agent prompt", "prompt for cursor",
            "prompt for claude code", "prompt for antigravity", "prompt for copilot",
            "implementation prompt", "prompt to build", "prompt to create"
        ])
        is_screen_creation = bool(re.search(r"\b(welcome and login screens?|login screen|signup screen|auth screens?|dashboard screen|settings screen)\b", q_lower))

        if is_prompt_directive or (is_build_request and any(w in q_lower for w in ["screen", "screens", "ui", "app", "application", "dashboard", "system", "service"])) or is_screen_creation:
            # Extract target platform if specified
            platform = "neutral"
            if "antigravity" in q_lower:
                platform = "antigravity"
            elif "cursor" in q_lower:
                platform = "cursor"
            elif "vscode" in q_lower or "vs code" in q_lower:
                platform = "vscode"
            elif "copilot" in q_lower:
                platform = "copilot"
            elif "claude code" in q_lower or "claude" in q_lower:
                platform = "claude_code"

            lang_info = LanguageDetector.detect_from_text(q)

            return {
                "mode": "DEVELOPMENT_PROMPT",
                "sub_capability": "PROMPT_ARCHITECT",
                "primary_technology": lang_info.get("language_name"),
                "framework": lang_info.get("framework"),
                "target_platform": platform,
                "confidence": 0.98,
                "reasoning": "Detected software component or application specification request requiring development prompt generation.",
                "routing_policy": policy
            }

        # 2. Check for Programming Intelligence Triggers (Debugging, Fixing, Code Generation, Refactoring)
        code_indicators = [
            "debug", "fix error", "fix bug", "internal server error", "traceback",
            "stack trace", "syntaxerror", "typeerror", "exception", "refactor",
            "write code", "function", "class", "algorithm", "compile", "unit test",
            "sql query", "regex", "fastapi error", "gradle error", "crash"
        ]
        has_code_keywords = any(k in q_lower for k in code_indicators)
        has_code_syntax = bool(re.search(r"(def\s+\w+\(|class\s+\w+|import\s+\w+|from\s+\w+\s+import|fun\s+\w+\(|val\s+\w+\s*:|const\s+\w+\s*=|function\s+\w+\()", q))

        # 3. Check for Mixed requests (e.g., "Explain authentication and implement Google Sign-In")
        has_explain = any(w in q_lower for w in ["explain", "what is", "how does", "tell me about"])
        has_implement = any(w in q_lower for w in ["implement", "write", "build", "code", "fix"])

        if has_explain and has_implement and (has_code_keywords or has_code_syntax):
            lang_info = LanguageDetector.detect_from_text(q)
            return {
                "mode": "MIXED",
                "sub_capability": "GENERAL_EXPLANATION_AND_PROGRAMMING_EXECUTION",
                "primary_technology": lang_info.get("language_name"),
                "framework": lang_info.get("framework"),
                "confidence": 0.96,
                "reasoning": "Request pairs conceptual explanation with practical code implementation.",
                "routing_policy": policy
            }

        if has_code_keywords or has_code_syntax:
            lang_info = LanguageDetector.detect_from_text(q)
            return {
                "mode": "PROGRAMMING",
                "sub_capability": "ADVANCED_PROGRAMMING_INTELLIGENCE",
                "primary_technology": lang_info.get("language_name"),
                "framework": lang_info.get("framework"),
                "confidence": 0.95,
                "reasoning": "Request entails code analysis, error detection, debugging, or code generation.",
                "routing_policy": policy
            }

        # 4. Default to General Intelligence
        return {
            "mode": "GENERAL",
            "sub_capability": "GENERAL_INTELLIGENCE",
            "primary_technology": None,
            "framework": None,
            "confidence": 0.99,
            "reasoning": "Standard conversational, factual inquiry, device telemetry, or reasoning request.",
            "routing_policy": policy
        }

