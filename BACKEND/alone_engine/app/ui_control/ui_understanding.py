"""
ALONE Dynamic UI Control Engine - UI Understanding & Ambiguity Resolver
Dynamically reasons over the current UI structure without application-specific assumptions.
Detects popups, modals, loading states, hidden search inputs, and scores target candidates.
"""

import re
from typing import List, Dict, Any, Optional, Tuple
from app.ui_control.models import UIElement, UITree
from app.ui_control.ui_tree import UITreeBuilder
from app.utils.logger import get_logger

logger = get_logger("ui_control.ui_understanding")


class UIUnderstandingEngine:
    """Analyzes the current UI tree to discover actionable elements, active popups, and resolve ambiguities."""

    POPUP_ROLES = {"sheet", "dialog", "alert", "modal", "popover", "window"}
    POPUP_KEYWORDS = ["cookie", "agree", "accept", "sign in", "login", "allow", "permission", "got it", "dismiss", "close"]

    LOADING_INDICATORS = ["loading", "please wait", "buffering", "spinner", "working..."]

    SEARCH_ROLES = {"textbox", "searchfield", "input", "combobox"}
    SEARCH_KEYWORDS = ["search", "find", "query", "lookup", "type here", "browse"]

    @classmethod
    def analyze_ui(cls, tree: UITree) -> Dict[str, Any]:
        """Provides dynamic semantic understanding of the currently active screen."""
        is_loading = cls.detect_loading_state(tree)
        popup_elements = cls.detect_active_popups(tree)
        search_field = cls.find_primary_search_field(tree)
        interactive_elements = UITreeBuilder.get_interactive_elements(tree)

        analysis = {
            "application": tree.application,
            "window": tree.window_title,
            "is_browser": tree.is_browser,
            "is_loading": is_loading,
            "has_blocking_popup": len(popup_elements) > 0,
            "popup_dismiss_candidate": popup_elements[0] if popup_elements else None,
            "search_field_visible": search_field is not None,
            "search_field": search_field,
            "interactive_count": len(interactive_elements),
            "summary": f"{tree.application} ('{tree.window_title}') - {len(interactive_elements)} interactive controls."
        }
        logger.info(f"UI Understanding: {analysis['summary']} (Loading: {is_loading}, Popup: {analysis['has_blocking_popup']})")
        return analysis

    @classmethod
    def detect_loading_state(cls, tree: UITree) -> bool:
        """Determines if the active window or webpage is currently in a loading state."""
        for el in tree.elements:
            text = (el.name or el.label or el.value or "").lower()
            if any(ind in text for ind in cls.LOADING_INDICATORS):
                return True
            if el.role in ["progressindicator", "spinner"]:
                return True
        return False

    @classmethod
    def detect_active_popups(cls, tree: UITree) -> List[UIElement]:
        """Identifies overlay dialogs, consent notices, or alerts that require dismissal."""
        dismiss_buttons: List[UIElement] = []
        for el in tree.elements:
            role = (el.role or "").lower()
            text = (el.name or el.label or "").lower()
            if role in ["button", "link"] and any(kw in text for kw in cls.POPUP_KEYWORDS):
                dismiss_buttons.append(el)
        return dismiss_buttons

    @classmethod
    def find_primary_search_field(cls, tree: UITree) -> Optional[UIElement]:
        """Locates the primary search input on the active screen."""
        candidates: List[Tuple[float, UIElement]] = []

        for el in tree.elements:
            role = (el.role or "").lower()
            name = (el.name or "").lower()
            label = (el.label or "").lower()
            placeholder = (el.metadata.get("placeholder", "") or "").lower()
            combined = f"{name} {label} {placeholder}"

            score = 0.0
            if role in cls.SEARCH_ROLES:
                score += 3.0
            elif role == "button" and any(k in combined for k in cls.SEARCH_KEYWORDS):
                # Search button that opens a search field
                score += 1.5

            if any(k in combined for k in cls.SEARCH_KEYWORDS):
                score += 4.0
            if "search" in (el.tag or "").lower():
                score += 2.0
            if el.focused:
                score += 1.0

            if score >= 3.0:
                candidates.append((score, el))

        if candidates:
            candidates.sort(key=lambda x: x[0], reverse=True)
            return candidates[0][1]
        return None

    @classmethod
    def rank_candidates(
        cls,
        target_description: str,
        elements: List[UIElement],
        min_confidence: float = 0.35
    ) -> List[Tuple[float, UIElement]]:
        """
        Ranks candidate UI elements against a natural-language description using:
        - visible text exact and partial matches
        - element role suitability
        - position (y coordinate / reading order for "first", "top", "second")
        - accessibility metadata
        """
        clean_target = target_description.strip().lower()
        candidates: List[Tuple[float, UIElement]] = []

        is_ordinal_first = any(w in clean_target for w in ["first", "1st", "top", "initial"])
        is_ordinal_second = any(w in clean_target for w in ["second", "2nd"])
        is_video_query = any(w in clean_target for w in ["video", "clip", "watch", "play"])

        # Strip ordinal markers from clean_target to evaluate core subject
        core_query = re.sub(r'\b(first|1st|second|2nd|third|3rd|relevant|the|one)\b', '', clean_target).strip()

        for el in elements:
            score = 0.0
            text = (el.name or el.label or el.value or "").lower()
            role = (el.role or "").lower()

            # Exact text match
            if core_query and core_query == text:
                score += 5.0
            elif core_query and core_query in text:
                score += 3.0
            elif any(w in text for w in core_query.split() if len(w) > 2):
                matches = sum(1 for w in core_query.split() if len(w) > 2 and w in text)
                score += (matches * 1.2)

            # Role relevance
            if is_video_query:
                if role in ["video", "link"] or "video" in (el.tag or "").lower():
                    score += 2.5
                if "watch?v=" in str(el.metadata.get("href", "")):
                    score += 4.0

            # Favor enabled and visible elements
            if el.enabled:
                score += 0.5
            if el.visible:
                score += 0.5

            if score >= min_confidence:
                candidates.append((score, el))

        # Sort primarily by score descending
        candidates.sort(key=lambda x: x[0], reverse=True)

        # Apply position heuristics for ordinals ("first", "second")
        if (is_ordinal_first or is_ordinal_second) and len(candidates) > 1:
            # Sort top candidates by vertical screen position (Y coordinate ascending)
            def get_y(item: Tuple[float, UIElement]) -> float:
                return item[1].bounds.y if item[1].bounds else 99999.0

            # Re-order top matched group by reading position
            top_group = [c for c in candidates if c[0] >= candidates[0][0] * 0.7]
            top_group.sort(key=get_y)
            if is_ordinal_first and top_group:
                return [(top_group[0][0] + 1.0, top_group[0][1])] + [c for c in candidates if c[1].id != top_group[0][1].id]
            elif is_ordinal_second and len(top_group) > 1:
                return [(top_group[1][0] + 1.0, top_group[1][1])] + [c for c in candidates if c[1].id != top_group[1][1].id]

        return candidates
