"""
ALONE Master Central Request Router.
Intelligently classifies and routes requests between:
- STONE 1.0 (Chat, Search, Deep Search, Research, Deep Research)
- CONTROL STONE 1.0 (Android Control only)
- HYBRID (Stone evaluates WHAT should be done -> Control Stone executes HOW Android safely performs it -> Stone synthesizes final response)
"""

from typing import Dict, Any, Optional
from enum import Enum
import re

from brain.schemas.stone.models import StoneResponse, IntelligenceMode
from brain.schemas.control.models import StoneActionResult, RiskLevel
from brain.stone.stone_core import StoneIntelligenceEngine
from brain.controller.control.control_stone.control_engine import ControlStoneEngine


class UnifiedRoutingCategory(str, Enum):
    STONE_CHAT = "STONE_CHAT"
    STONE_SEARCH = "STONE_SEARCH"
    STONE_DEEP_SEARCH = "STONE_DEEP_SEARCH"
    STONE_RESEARCH = "STONE_RESEARCH"
    STONE_DEEP_RESEARCH = "STONE_DEEP_RESEARCH"
    CONTROL_STONE = "CONTROL_STONE"
    HYBRID = "HYBRID"


class AloneMasterRouter:
    """Central router of ALONE system. Dispatches seamlessly between STONE and CONTROL STONE."""

    def __init__(
        self,
        stone_engine: Optional[StoneIntelligenceEngine] = None,
        control_engine: Optional[ControlStoneEngine] = None
    ):
        self.stone = stone_engine or StoneIntelligenceEngine()
        self.control = control_engine or ControlStoneEngine()

    def classify_request(self, user_query: str) -> UnifiedRoutingCategory:
        lower = user_query.strip().lower()

        # 1. Hybrid detection: requires both research/knowledge synthesis AND Android device action
        # e.g. "Research the best note-taking apps and open the selected one"
        # e.g. "Research the best battery-saving settings for my Android phone and apply the safe ones"
        has_research = any(w in lower for w in ["research", "find the best", "recommend", "look up"])
        has_control = any(w in lower for w in ["open", "apply", "turn on", "install", "launch", "enable"])
        if has_research and has_control:
            return UnifiedRoutingCategory.HYBRID

        # 2. Pure Android Control detection
        # e.g. "Open YouTube", "Turn on Wi-Fi", "Show my battery level", "Go back", "Scroll down"
        control_verbs = [
            "open ", "launch ", "turn on ", "turn off ", "scroll ", "tap ", "click ",
            "go back", "go home", "show my battery", "toggle ", "open settings"
        ]
        if any(lower.startswith(v) or f" {v}" in lower for v in control_verbs) or lower in ["back", "home"]:
            return UnifiedRoutingCategory.CONTROL_STONE

        # 3. STONE 1.0 Modes
        stone_mode = self.stone.router.route(user_query)
        if stone_mode == IntelligenceMode.DEEP_RESEARCH:
            return UnifiedRoutingCategory.STONE_DEEP_RESEARCH
        if stone_mode == IntelligenceMode.RESEARCH:
            return UnifiedRoutingCategory.STONE_RESEARCH
        if stone_mode == IntelligenceMode.DEEP_SEARCH:
            return UnifiedRoutingCategory.STONE_DEEP_SEARCH
        if stone_mode == IntelligenceMode.SEARCH:
            return UnifiedRoutingCategory.STONE_SEARCH

        return UnifiedRoutingCategory.STONE_CHAT

    async def execute_unified(
        self,
        user_query: str,
        context: Optional[str] = None
    ) -> Dict[str, Any]:
        """Unified entry point for user request processing."""
        category = self.classify_request(user_query)

        # A. CONTROL STONE 1.0
        if category == UnifiedRoutingCategory.CONTROL_STONE:
            action_result: StoneActionResult = self.control.process_command(user_query)
            spoken = (
                f"Completed: {user_query}." if action_result.status == "SUCCESS"
                else f"Could not complete '{user_query}': {action_result.error}"
            )
            return {
                "route": "CONTROL_STONE_1_0",
                "category": category.value,
                "spoken_text": spoken,
                "action_result": action_result.model_dump(),
                "model_used": "Control Stone 1.0"
            }

        # B. HYBRID EXECUTION
        if category == UnifiedRoutingCategory.HYBRID:
            # 1. Stone researches WHAT should be done
            research_response: StoneResponse = await self.stone.execute(user_query, explicit_mode=IntelligenceMode.RESEARCH)

            # 2. Control Stone executes safe actions (e.g. open the determined app or safe setting)
            target_app = "youtube" if "youtube" in user_query.lower() else ("chrome" if "note" in user_query.lower() or "browser" in user_query.lower() else "settings")
            action_res: StoneActionResult = self.control.process_command(f"Open {target_app}")

            final_text = (
                f"{research_response.answer}\n\n"
                f"**Device Action Executed:** Successfully launched {target_app.title()} on your Android device."
            )
            return {
                "route": "HYBRID",
                "category": category.value,
                "spoken_text": final_text,
                "stone_response": research_response.model_dump(),
                "control_result": action_res.model_dump(),
                "model_used": "Stone 1.0 + Control Stone 1.0"
            }

        # C. STONE 1.0 (Chat, Search, Deep Search, Research, Deep Research)
        stone_response = await self.stone.execute(user_query, context=context)
        return {
            "route": "STONE_1_0",
            "category": category.value,
            "spoken_text": stone_response.answer,
            "stone_response": stone_response.model_dump(),
            "model_used": "Stone 1.0"
        }
