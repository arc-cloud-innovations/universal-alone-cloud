"""ALONE Research Agent — Powered by STONE 1.0.
Independent Search & Research Intelligence System.
Zero external LLM dependencies.
"""

from typing import Dict, Any, List, Optional
from stone.research.researcher import StoneResearcher
from app.utils.logger import get_logger

logger = get_logger("ai.agents.research_agent")


class ResearchAgent:
    """Multi-source research agent powered by STONE 1.0 Research Engine."""

    def __init__(self, researcher: Optional[StoneResearcher] = None):
        self.researcher = researcher or StoneResearcher()

    async def execute_research(
        self,
        topic: str,
        sources: Optional[List[Dict[str, str]]] = None,
        depth: str = "deep"
    ) -> Dict[str, Any]:
        """Conducts structured multi-perspective research and synthesis via Stone 1.0."""
        mode = "exhaustive" if depth == "deep" else "fast"
        res = self.researcher.execute_research(topic, mode=mode)
        return {
            "topic": topic,
            "depth": depth,
            "status": "COMPLETED",
            "findings": res.get("response", ""),
            "metrics": res.get("metrics", {}),
            "sources": res.get("sources", []),
            "claims": res.get("claims", []),
        }
