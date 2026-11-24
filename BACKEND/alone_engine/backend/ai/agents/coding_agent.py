"""ALONE Coding Agent — Powered by STONE 1.0.
Specialized software engineering assistance using STONE 1.0.
Zero external LLM dependencies.
"""

from typing import Dict, Any, List, Optional
from app.ai.stone_client import get_stone_client, StoneClient
from app.utils.logger import get_logger

logger = get_logger("ai.agents.coding_agent")


class CodingAgent:
    """Specialized coding assistant powered by STONE 1.0."""

    def __init__(self, client: Optional[StoneClient] = None):
        self.client = client or get_stone_client()

    async def analyze_and_suggest(
        self,
        task: str,
        code_context: Optional[str] = None,
        language: str = "python"
    ) -> Dict[str, Any]:
        prompt = f"Analyze and provide recommendations for the following {language} task:\n{task}"
        if code_context:
            prompt += f"\n\nContext:\n```{language}\n{code_context}\n```"

        res = await self.client.generate_chat([{"role": "user", "content": prompt}])
        reply = res["choices"][0]["message"]["content"]

        return {
            "task": task,
            "language": language,
            "status": "COMPLETED",
            "analysis": reply,
            "suggested_diff": None,
        }
