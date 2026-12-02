"""
Stone 4.0 - Layout Analyzer
===========================
Groups elements into visual regions (headers, lists, cards, navigation bars)
and extracts ordered list items for ordinal references (Section 10 & 13).
"""

from typing import List, Dict, Any, Tuple, Optional
from backend.stone.vision.models import UIElement, VisualRegion


class LayoutAnalyzer:
    """Analyzes spatial layout and groupings of UI elements."""

    @classmethod
    def analyze_regions(
        cls,
        elements: List[UIElement],
        screen_width: int = 1080,
        screen_height: int = 2400
    ) -> List[VisualRegion]:
        """Detects high-level regions: header, content list, navigation bar."""
        regions: List[VisualRegion] = []
        if not elements:
            return regions

        header_elems: List[str] = []
        footer_elems: List[str] = []
        body_elems: List[str] = []

        header_threshold = int(screen_height * 0.15)
        footer_threshold = int(screen_height * 0.85)

        for el in elements:
            cy = el.center[1]
            if cy <= header_threshold:
                header_elems.append(el.id)
            elif cy >= footer_threshold:
                footer_elems.append(el.id)
            else:
                body_elems.append(el.id)

        if header_elems:
            regions.append(VisualRegion(
                type="header",
                description="Top header / toolbar region",
                bounds={"left": 0, "top": 0, "right": screen_width, "bottom": header_threshold},
                element_ids=header_elems,
                confidence=0.92
            ))

        if body_elems:
            regions.append(VisualRegion(
                type="content_area",
                description="Main content and scrollable elements",
                bounds={"left": 0, "top": header_threshold, "right": screen_width, "bottom": footer_threshold},
                element_ids=body_elems,
                confidence=0.90
            ))

        if footer_elems:
            regions.append(VisualRegion(
                type="navigation_bar",
                description="Bottom navigation or action bar",
                bounds={"left": 0, "top": footer_threshold, "right": screen_width, "bottom": screen_height},
                element_ids=footer_elems,
                confidence=0.92
            ))

        return regions

    @classmethod
    def extract_ordered_items(cls, elements: List[UIElement], query_hint: Optional[str] = None) -> List[UIElement]:
        """
        Sorts content items vertically for ordinal reference resolution
        (e.g., 'the first result', 'the second video').
        """
        is_result_query = bool(query_hint and any(kw in query_hint.lower() for kw in ["result", "video", "movie"]))

        content_items = []
        for el in elements:
            if el.height <= 10:
                continue
            # If looking for results/videos, ignore top navigation/header toolbar elements
            if is_result_query and el.bottom <= 250:
                continue
            if el.clickable or el.editable or el.type in ["card", "button", "text", "list", "unknown"] or el.text:
                content_items.append(el)

        # Sort primarily by vertical Y position, then X position
        content_items.sort(key=lambda el: (el.top, el.left))
        return content_items
