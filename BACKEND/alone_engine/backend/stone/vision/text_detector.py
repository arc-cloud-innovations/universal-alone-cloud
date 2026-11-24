"""
Stone 4.0 - Text Detector & Screen Reader
=========================================
Extracts, structures, and formats visible text for screen reading (Section 19).
Preserves semantic structure (titles, buttons, values, alerts) instead of raw dumping.
"""

from typing import List, Dict, Any, Optional
from backend.stone.vision.models import UIElement, ScreenContext
from backend.stone.vision.sanitizer import ScreenSanitizer


class TextDetector:
    """Processes and formats text extracted from screen elements and OCR."""

    @classmethod
    def extract_structured_reading(cls, context: ScreenContext) -> str:
        """
        Organizes visible text into an informative, structured reading of the screen.
        """
        titles: List[str] = []
        buttons: List[str] = []
        inputs: List[str] = []
        content_lines: List[str] = []

        seen_texts = set()

        for el in context.elements:
            t = (el.text or el.content_description or "").strip()
            if not t or t in seen_texts:
                continue
            seen_texts.add(t)

            sanitized = ScreenSanitizer.sanitize_screen_text(t)

            if el.type == "button" or el.clickable:
                buttons.append(sanitized)
            elif el.type == "input" or el.editable:
                inputs.append(f"{sanitized} (input field)")
            elif el.top < int(context.height * 0.15) and len(t) < 60:
                titles.append(sanitized)
            else:
                content_lines.append(sanitized)

        # Build readable output
        parts = []
        app_display = context.app_name or context.package_name or "Application"
        parts.append(f"Screen: {app_display} ({context.screen_state})")

        if titles:
            parts.append(f"Title / Header: {', '.join(titles)}")

        if content_lines:
            parts.append("Visible Content:\n- " + "\n- ".join(content_lines[:15]))

        if buttons:
            parts.append(f"Interactive Buttons: {', '.join(buttons[:8])}")

        if inputs:
            parts.append(f"Input Fields: {', '.join(inputs[:5])}")

        return "\n\n".join(parts)
