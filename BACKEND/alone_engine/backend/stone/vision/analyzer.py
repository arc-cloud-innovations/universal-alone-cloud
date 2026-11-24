"""
Stone 4.0 - Screen Analyzer Pipeline
====================================
Implements Section 10 Screen Understanding Pipeline:
Screenshot + Accessibility Tree -> Screen Sanitizer -> OCR -> UI Element Detection ->
Visual Region Detection -> Layout Analysis -> App Detection -> Screen State Detection -> Screen Context.
"""

from typing import List, Dict, Any, Optional
from datetime import datetime, timezone
import uuid

from backend.stone.vision.models import ScreenContext, UIElement, VisualRegion
from backend.stone.vision.ui_detector import UIDetector
from backend.stone.vision.sanitizer import ScreenSanitizer
from backend.stone.vision.privacy import ScreenPrivacyManager
from backend.stone.vision.layout_analyzer import LayoutAnalyzer
from backend.stone.vision.app_detector import AppDetector
from backend.stone.vision.state_detector import ScreenStateDetector
from backend.stone.vision.cache import ScreenCacheManager


class ScreenAnalyzer:
    """Orchestrates screen ingestion, sanitization, parsing, and context generation."""

    def __init__(self, cache_manager: Optional[ScreenCacheManager] = None):
        self.cache_manager = cache_manager or ScreenCacheManager()
        self.ui_detector = UIDetector()

    def process_screen(
        self,
        ui_hierarchy: Optional[List[Dict[str, Any]]] = None,
        package_name: Optional[str] = None,
        app_name: Optional[str] = None,
        screenshot_bytes: Optional[bytes] = None,
        width: int = 1080,
        height: int = 2400,
        orientation: str = "portrait"
    ) -> ScreenContext:
        """
        Executes the end-to-end screen understanding pipeline.
        """
        # 1. UI Element Detection from Accessibility Tree
        elements: List[UIElement] = self.ui_detector.extract_elements(ui_hierarchy or [])

        # 2. Extract Visible Text
        visible_text: List[str] = []
        for el in elements:
            t = el.text or el.content_description
            if t and t not in visible_text:
                visible_text.append(t)

        # 3. Privacy & Redaction Pass
        redacted_fields: List[str] = []
        is_sensitive = False
        for el in elements:
            el, was_redacted = ScreenPrivacyManager.redact_element(el)
            if was_redacted:
                is_sensitive = True
                redacted_fields.append(el.resource_id or el.id)

        # 4. App Detection
        resolved_app = AppDetector.resolve_app_name(package_name, app_name)

        # 5. Layout Analysis & Visual Regions
        visual_regions: List[VisualRegion] = LayoutAnalyzer.analyze_regions(elements, width, height)

        # 6. Screen State Detection
        detected_state, state_conf = ScreenStateDetector.detect_state(package_name or "", elements, visible_text)

        # 7. Screen Hash Computation
        screen_hash = ScreenCacheManager.compute_screen_hash(package_name, elements, visible_text)

        # 8. Assemble ScreenContext
        context = ScreenContext(
            screen_id=f"scr_{uuid.uuid4().hex[:8]}",
            package_name=package_name,
            app_name=resolved_app,
            width=width,
            height=height,
            orientation=orientation,
            timestamp=datetime.now(timezone.utc),
            elements=elements,
            visible_text=visible_text,
            visual_regions=visual_regions,
            screen_state=detected_state,
            screen_hash=screen_hash,
            is_sensitive=is_sensitive,
            redacted_fields=list(set(redacted_fields))
        )

        # Final screen privacy verification
        context = ScreenPrivacyManager.redact_screen_context(context)

        # Cache valid context
        self.cache_manager.put_cached_context(context)

        return context
