"""
ALONE Intent Analyzer
=====================
Classifies natural language user requests into concrete objectives using high-speed heuristics
and Mistral LLM cognitive classification.
"""

import re
import json
from typing import Dict, Any, Optional
from app.ai.schemas import IntentType, IntentResult
from app.ai.stone_client import stone_client, FAST_MODEL
from app.utils.logger import get_logger

logger = get_logger("ai.intent_analyzer")


class IntentAnalyzer:
    """Classifies user requests into standardized IntentTypes."""

    def __init__(self):
        pass

    async def analyze_intent(self, text: str, context: Optional[Dict[str, Any]] = None) -> IntentResult:
        """Determines the user intent from text and environmental context."""
        cleaned = text.strip()
        lower = cleaned.lower()

        # 1. Fast Heuristic Classification (Zero-Latency for common tasks)
        if lower.startswith("open ") or lower.startswith("launch "):
            app_target = cleaned[5:].strip()
            return IntentResult(
                intent=IntentType.OPEN_APPLICATION,
                confidence=0.98,
                target_app=app_target,
                parameters={"app_name": app_target}
            )

        if any(lower.startswith(p) for p in ["search youtube", "search google", "search the web", "browse "]):
            return IntentResult(
                intent=IntentType.SEARCH_WEB,
                confidence=0.95,
                parameters={"query": cleaned}
            )

        if "ram" in lower or "cpu" in lower or "battery" in lower or "disk" in lower or "storage" in lower:
            return IntentResult(
                intent=IntentType.SYSTEM_STATUS,
                confidence=0.95,
                parameters={"metric": "hardware"}
            )

        if any(kw in lower for kw in ["volume", "brightness", "mute", "unmute", "wifi", "wi-fi", "bluetooth"]):
            return IntentResult(
                intent=IntentType.SYSTEM_CONTROL,
                confidence=0.92,
                parameters={"command": cleaned}
            )

        if any(kw in lower for kw in ["play", "pause", "next song", "previous track"]):
            return IntentResult(
                intent=IntentType.MEDIA_CONTROL,
                confidence=0.92,
                parameters={"action": cleaned}
            )

        if any(lower.startswith(p) for p in ["click ", "type ", "press ", "scroll ", "select ", "find ", "read window", "explain this"]):
            return IntentResult(
                intent=IntentType.UI_INTERACTION,
                confidence=0.90,
                parameters={"action": cleaned}
            )

        if " and " in lower or (lower.startswith("open ") and ("search" in lower or "find" in lower)):
            return IntentResult(
                intent=IntentType.MULTI_STEP_TASK,
                confidence=0.90,
                parameters={"task_chain": cleaned}
            )

        # GitHub Cloud Automation Operations
        if any(w in lower for w in ["github", "repo", "repos", "repository", "pull request", "pr", "branch", "issue"]) and not any(w in lower for w in ["what is github", "who owns github"]):
            tool_name = "github_list_repositories"
            params = {}
            # Match repo name if mentioned
            repo_match = re.search(r"\b(?:in|on|for|of|repository|repo)\s+([a-zA-Z0-9_\-\/]+)\b", cleaned)
            if repo_match:
                params["repository"] = repo_match.group(1).strip()

            if any(k in lower for k in ["list repo", "my repo", "show repo", "get repo", "all repo", "my repositories", "list repositories"]):
                tool_name = "github_list_repositories"
            elif any(k in lower for k in ["inspect", "analyze repo", "check repo", "structure of", "explore repo"]):
                tool_name = "github_inspect_repository"
            elif any(k in lower for k in ["create issue", "new issue", "file issue", "open issue", "report issue"]):
                tool_name = "github_create_issue"
                title_match = re.search(r"\b(?:titled|named|title|with title)\s+['\"]?([^'\"]+)['\"]?", cleaned, re.I)
                params["title"] = title_match.group(1).strip() if title_match else "Issue reported via ALONE AI"
            elif any(k in lower for k in ["list issue", "show issue", "get issue", "check issue", "open issues"]):
                tool_name = "github_list_issues"
            elif any(k in lower for k in ["create pr", "open pr", "new pr", "create pull request", "make a pr"]):
                tool_name = "github_create_pull_request"
            elif any(k in lower for k in ["list pr", "show pr", "pull requests", "open prs"]):
                tool_name = "github_list_pull_requests"
            elif any(k in lower for k in ["branches", "branch list", "list branch"]):
                tool_name = "github_list_branches"

            params["tool"] = tool_name
            return IntentResult(
                intent=IntentType.GITHUB_OPERATION,
                confidence=0.96,
                parameters=params
            )

        # 2. Mistral LLM Cognitive Analysis for Complex or Ambiguous Queries
        try:
            prompt = f"""Classify the intent of this user command:
Command: "{cleaned}"
Active Context: {json.dumps(context or {})}

Allowed Intents:
OPEN_APPLICATION, SEARCH_WEB, FILE_SEARCH, SYSTEM_STATUS, MEDIA_CONTROL, SYSTEM_CONTROL, UI_INTERACTION, CODE_ANALYSIS, CODE_MODIFICATION, COMMUNICATION, INFORMATION_REQUEST, MULTI_STEP_TASK.

Respond with valid JSON:
{{"intent": "INTENT_NAME", "confidence": 0.95, "parameters": {{}}, "is_ambiguous": false, "clarification": null}}"""

            resp = await stone_client.generate_chat(
                messages=[{"role": "user", "content": prompt}],
                model=FAST_MODEL,
                temperature=0.0,
                max_tokens=150,
                response_format={"type": "json_object"}
            )
            data = resp if isinstance(resp, dict) else json.loads(resp)
            matched_intent = getattr(IntentType, data.get("intent", "INFORMATION_REQUEST"), IntentType.INFORMATION_REQUEST)
            return IntentResult(
                intent=matched_intent,
                confidence=float(data.get("confidence", 0.85)),
                parameters=data.get("parameters", {}),
                is_ambiguous=bool(data.get("is_ambiguous", False)),
                clarification=data.get("clarification")
            )
        except Exception as e:
            logger.warning(f"Stone intent analysis notice: {e}")
            return IntentResult(intent=IntentType.INFORMATION_REQUEST, confidence=0.7, parameters={"query": cleaned})

    def analyze(self, text: str, context: Optional[Dict[str, Any]] = None) -> IntentResult:
        """Synchronous wrapper for intent analysis."""
        cleaned = text.strip()
        lower = cleaned.lower()

        # Check heuristics first for instant sync resolution
        if lower.startswith("open ") or lower.startswith("launch "):
            app_target = cleaned[5:].strip()
            return IntentResult(
                intent=IntentType.OPEN_APPLICATION,
                confidence=0.98,
                target_app=app_target,
                raw_query=cleaned,
                parameters={"app_name": app_target}
            )

        if any(lower.startswith(p) for p in ["search youtube", "search google", "search the web", "browse "]):
            return IntentResult(
                intent=IntentType.SEARCH_WEB,
                confidence=0.95,
                raw_query=cleaned,
                parameters={"query": cleaned}
            )

        if "ram" in lower or "cpu" in lower or "battery" in lower or "disk" in lower:
            return IntentResult(
                intent=IntentType.SYSTEM_STATUS,
                confidence=0.95,
                raw_query=cleaned,
                parameters={"metric": "hardware"}
            )

        if any(kw in lower for kw in ["volume", "brightness", "mute", "unmute", "wifi", "wi-fi"]):
            return IntentResult(
                intent=IntentType.SYSTEM_CONTROL,
                confidence=0.92,
                raw_query=cleaned,
                parameters={"command": cleaned}
            )

        if any(kw in lower for kw in ["screenshot", "screen shot"]):
            return IntentResult(
                intent=IntentType.SYSTEM_CONTROL,
                confidence=0.95,
                raw_query=cleaned,
                parameters={"action": "TAKE_SCREENSHOT"}
            )

        # Fallback to async loop if running, or default
        try:
            import asyncio
            loop = asyncio.get_event_loop()
            if loop.is_running():
                return IntentResult(intent=IntentType.INFORMATION_REQUEST, confidence=0.8, raw_query=cleaned, parameters={"query": cleaned})
            res = loop.run_until_complete(self.analyze_intent(text, context))
            res.raw_query = cleaned
            return res
        except Exception:
            return IntentResult(intent=IntentType.INFORMATION_REQUEST, confidence=0.8, raw_query=cleaned, parameters={"query": cleaned})


intent_analyzer = IntentAnalyzer()
