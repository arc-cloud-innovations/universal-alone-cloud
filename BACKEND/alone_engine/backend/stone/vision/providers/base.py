"""
Stone 4.0 - Vision & Text Provider Interfaces
=============================================
Abstract provider abstractions preventing model lock-in (Sections 8, 28, 52, 53).
Stone can use local OCR/UI analyzers, Google, OpenAI, Anthropic, or custom providers
without modifying core business logic.
"""

from abc import ABC, abstractmethod
from typing import List, Dict, Any, Optional
from backend.stone.vision.models import ScreenContext, UIElement


class TextDetectionProvider(ABC):
    """Abstract text detection / OCR provider."""

    @abstractmethod
    async def detect_text(self, image_data: Optional[bytes] = None, context: Optional[Dict[str, Any]] = None) -> List[str]:
        """Extracts visible text lines from an image or screen context."""
        pass


class VisionProvider(ABC):
    """Abstract vision model provider for screen visual understanding."""

    @abstractmethod
    async def analyze(
        self,
        image_data: Optional[bytes] = None,
        context: Optional[ScreenContext] = None,
        prompt: Optional[str] = None
    ) -> Dict[str, Any]:
        """Analyzes screen visual content and returns structured findings."""
        pass
