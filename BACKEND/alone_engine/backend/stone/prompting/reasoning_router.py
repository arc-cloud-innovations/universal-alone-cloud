"""
Stone Reasoning Strategy Router
===============================
Selects the optimal reasoning strategy and execution engine (Section 17, 30-33).
"""

from typing import Tuple, Dict, Any, List
from backend.stone.prompting.schemas import StoneIntent, ReasoningStrategy


class ReasoningRouter:
    """Selects the reasoning strategy based on intent, knowledge requirements, and constraints."""

    @classmethod
    def route(
        cls,
        intent: StoneIntent,
        knowledge_reqs: List[str],
        depth: str,
        constraints: Dict[str, Any]
    ) -> Tuple[ReasoningStrategy, Dict[str, bool], List[str]]:
        """
        Determines the reasoning strategy, required capability flags, and suggested tools.
        Returns:
            (strategy: ReasoningStrategy, engine_flags: dict, tool_requirements: list)
        """
        engine_flags = {
            "research_required": False,
            "vision_required": False,
            "agent_required": False,
            "memory_required": False,
            "tool_required": False
        }
        tools: List[str] = []

        # 1. Calculation
        if intent == StoneIntent.CALCULATION:
            engine_flags["tool_required"] = True
            tools.append("calculator")
            return ReasoningStrategy.DIRECT, engine_flags, tools

        # 2. Vision / Screen
        if intent in [StoneIntent.VISION, StoneIntent.SCREEN_UNDERSTANDING]:
            engine_flags["vision_required"] = True
            return ReasoningStrategy.VISION, engine_flags, tools

        # 3. Agent Task / Android Control
        if intent == StoneIntent.AGENT_TASK:
            engine_flags["agent_required"] = True
            engine_flags["tool_required"] = True
            tools.append("android.open_app")
            return ReasoningStrategy.AGENT, engine_flags, tools

        # 4. Deep Research / Current Information
        if intent in [StoneIntent.DEEP_RESEARCH, StoneIntent.CURRENT_INFORMATION] or depth == "RESEARCH":
            engine_flags["research_required"] = True
            tools.append("deep_research")
            return ReasoningStrategy.RESEARCH, engine_flags, tools

        # 5. Memory
        if intent in [StoneIntent.MEMORY_SAVE, StoneIntent.MEMORY_RECALL, StoneIntent.MEMORY_FORGET]:
            engine_flags["memory_required"] = True
            return ReasoningStrategy.MEMORY, engine_flags, tools

        # 6. Comparison
        if intent == StoneIntent.COMPARISON:
            return ReasoningStrategy.COMPARATIVE, engine_flags, tools

        # 7. Coding & Debugging
        if intent in [StoneIntent.CODING, StoneIntent.DEBUGGING, StoneIntent.CODE_REVIEW]:
            return ReasoningStrategy.DEBUGGING if intent == StoneIntent.DEBUGGING else ReasoningStrategy.CODING, engine_flags, tools

        # 8. Follow-up / Contextual
        if intent == StoneIntent.FOLLOW_UP:
            return ReasoningStrategy.CONTEXTUAL, engine_flags, tools

        # Default
        return ReasoningStrategy.DIRECT, engine_flags, tools
