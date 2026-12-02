"""
Stone 4.0 - Local Vision & OCR Providers
========================================
Local, deterministic providers that run on-device / locally without cloud dependencies
or latency (Section 29 Hybrid Strategy).
"""

from typing import List, Dict, Any, Optional
from backend.stone.vision.models import ScreenContext, UIElement, VisualRegion
from backend.stone.vision.providers.base import VisionProvider, TextDetectionProvider


class LocalTextDetectionProvider(TextDetectionProvider):
    """Local text extractor operating over accessibility text and local OCR."""

    async def detect_text(self, image_data: Optional[bytes] = None, context: Optional[Dict[str, Any]] = None) -> List[str]:
        texts: List[str] = []
        if context and "elements" in context:
            for elem in context["elements"]:
                t = elem.get("text")
                d = elem.get("content_description")
                if t and t not in texts:
                    texts.append(t)
                elif d and d not in texts:
                    texts.append(d)
        return texts


class LocalVisionProvider(VisionProvider):
    """Local vision provider evaluating UI hierarchy, bounding boxes, and screen state."""

    async def analyze(
        self,
        image_data: Optional[bytes] = None,
        context: Optional[ScreenContext] = None,
        prompt: Optional[str] = None
    ) -> Dict[str, Any]:
        if not context:
            return {
                "summary": "Empty screen context",
                "screen_state": "unknown",
                "confidence": 0.5,
                "objects": []
            }

        # Analyze visible elements
        elem_types = [el.type for el in context.elements]
        total_elements = len(context.elements)
        button_count = elem_types.count("button")
        input_count = elem_types.count("input")
        image_count = elem_types.count("image") + elem_types.count("icon")

        return {
            "summary": f"Screen for {context.app_name or context.package_name or 'unknown app'} with {total_elements} elements.",
            "screen_state": context.screen_state,
            "confidence": 0.94,
            "element_stats": {
                "buttons": button_count,
                "inputs": input_count,
                "images": image_count
            },
            "is_sensitive": context.is_sensitive
        }
