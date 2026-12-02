"""
Stone 4.0 - Remote Vision Provider
==================================
Pluggable remote multimodal vision provider for complex scene understanding,
charts, and images where local accessibility tree is insufficient (Section 28).
"""

from typing import Dict, Any, Optional
from backend.stone.vision.models import ScreenContext
from backend.stone.vision.providers.base import VisionProvider


class RemoteVisionProvider(VisionProvider):
    """Remote vision model provider (e.g. Gemini, OpenAI, Claude)."""

    def __init__(self, api_key: Optional[str] = None, model_name: str = "gemini-1.5-flash"):
        self.api_key = api_key
        self.model_name = model_name

    async def analyze(
        self,
        image_data: Optional[bytes] = None,
        context: Optional[ScreenContext] = None,
        prompt: Optional[str] = None
    ) -> Dict[str, Any]:
        # Fallback / mock remote analyzer if no remote connection active
        app_name = context.app_name if context else "Current App"
        return {
            "provider": "remote",
            "model": self.model_name,
            "analysis": f"Visual observation of {app_name}: {prompt or 'general screen analysis'}",
            "confidence": 0.91
        }
