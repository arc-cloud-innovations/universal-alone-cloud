"""
ALONE Dynamic UI Control Engine - Screen & UI Observer
Dispatches across macOS Accessibility, Browser DOM, and Apple Vision Neural OCR
to provide unified semantic observation of the active window.
"""

from typing import List, Dict, Any, Optional
from app.ui_control.models import UIElement, UITree
from app.ui_control.context import UIContext
from app.ui_control.ui_tree import UITreeBuilder
from app.ui_control.macos.accessibility import MacOSAccessibility
from app.ui_control.macos.ui_inspector import MacOSUIInspector
from app.ui_control.browser.page_observer import BrowserPageObserver
from app.utils.logger import get_logger

logger = get_logger("ui_control.screen_observer")


class ScreenObserver:
    """Master Screen and UI Observer for dynamic interface capture."""

    BROWSER_PROCESSES = ["google chrome", "chrome", "safari", "brave", "edge", "arc", "firefox"]

    @classmethod
    def observe(cls, context: Optional[UIContext] = None) -> UIContext:
        """Captures active application, active window, and semantic UI elements into UIContext."""
        ctx = context or UIContext()
        front_app = MacOSAccessibility.get_frontmost_app()
        is_browser = front_app.lower() in cls.BROWSER_PROCESSES

        ctx.active_application = front_app
        ctx.is_browser = is_browser

        elements: List[UIElement] = []

        # 1. Primary: Browser Semantic Inspection
        if is_browser:
            page_data = BrowserPageObserver.inspect_page(front_app)
            ctx.window_title = page_data.get("title") or MacOSAccessibility.get_window_title(front_app)
            ctx.url = page_data.get("url") or None
            elements = page_data.get("elements", [])

        # 2. Secondary: Native macOS Accessibility Inspection
        if not elements:
            native_data = MacOSUIInspector.inspect()
            ctx.window_title = native_data.get("window_title", "")
            ctx.url = None
            elements = native_data.get("elements", [])

        # 3. Fallback: Neural Vision Marked Frames OCR (when accessibility tree is sparse)
        if len(elements) < 2:
            try:
                from app.ui_control.marked_frames import MarkedFrameEngine
                frames = MarkedFrameEngine.capture_and_mark_screen(front_app)
                for frame in frames:
                    b = frame.bounds or {}
                    bounds_obj = ElementBounds(
                        x=float(b.get("x", 0.0)),
                        y=float(b.get("y", 0.0)),
                        width=float(b.get("width", 0.0)),
                        height=float(b.get("height", 0.0))
                    )
                    el = UIElement(
                        id=f"frame_{frame.index}",
                        role=frame.role or "card",
                        name=frame.title or frame.full_text,
                        label=frame.full_text,
                        enabled=True,
                        visible=True,
                        bounds=bounds_obj,
                        metadata={"role": frame.role, "action_button": frame.action_button_label}
                    )
                    elements.append(el)
            except Exception as e:
                logger.debug(f"Vision fallback observation note: {e}")

        ctx.observed_elements = elements

        # Cache elements in context memory for fast lookup
        for el in elements:
            key = f"{el.role}_{el.name}" if el.name else el.id
            if key:
                ctx.remember_element(key, el)

        logger.info(f"Screen Observer captured {len(elements)} elements for {ctx.active_application} ('{ctx.window_title}')")
        return ctx

    @classmethod
    def get_ui_tree(cls, context: Optional[UIContext] = None) -> UITree:
        """Returns a structured UITree representation of the active window."""
        ctx = cls.observe(context)
        return UITreeBuilder.build(
            application=ctx.active_application,
            window_title=ctx.window_title,
            elements=ctx.observed_elements,
            is_browser=ctx.is_browser,
            url=ctx.url
        )


# Backward compatibility alias
UIObserver = ScreenObserver
