"""
Stone 4.0 - Element Detector
============================
High-level element detection service providing search, categorization,
and visual element retrieval.
"""

from typing import List, Optional
from backend.stone.vision.models import UIElement
from backend.stone.vision.ui_detector import UIDetector


class ElementDetector:
    """Detects and filters UI elements based on specific criteria."""

    def __init__(self):
        self.detector = UIDetector()

    def detect_interactive_elements(self, elements: List[UIElement]) -> List[UIElement]:
        """Filters down to interactive elements (buttons, inputs, clickable cards, switches)."""
        return [el for el in elements if el.clickable or el.editable or el.scrollable]

    def find_by_text(self, elements: List[UIElement], query_text: str, case_sensitive: bool = False) -> List[UIElement]:
        """Finds elements whose text or content description matches the query."""
        q = query_text if case_sensitive else query_text.lower()
        matches = []
        for el in elements:
            t = el.text if case_sensitive else (el.text or "").lower()
            d = el.content_description if case_sensitive else (el.content_description or "").lower()
            if q in t or q in d:
                matches.append(el)
        return matches

    def find_buttons(self, elements: List[UIElement]) -> List[UIElement]:
        """Finds all button elements."""
        return [el for el in elements if el.type == "button" or el.clickable]

    def find_inputs(self, elements: List[UIElement]) -> List[UIElement]:
        """Finds all input fields."""
        return [el for el in elements if el.type == "input" or el.editable]
