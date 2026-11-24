"""
Stone 4.0 - Screen State Detector
=================================
Identifies the high-level semantic UI state of an Android screen (Section 11).
Examples: home, search, search_results, video_player, login, settings, dialog,
permission_dialog, loading, error, form, chat, browser, unknown.
"""

from typing import List, Tuple, Dict, Any
from backend.stone.vision.models import UIElement


class ScreenStateDetector:
    """Classifies the functional state of the screen with a confidence rating."""

    @classmethod
    def detect_state(
        cls,
        package_name: str,
        elements: List[UIElement],
        visible_text: List[str]
    ) -> Tuple[str, float]:
        """
        Infers the screen state and returns (state_name, confidence).
        """
        all_text = " ".join([t.lower() for t in visible_text] + [
            (el.text or "").lower() + " " + (el.content_description or "").lower()
            for el in elements
        ])
        pkg = (package_name or "").lower()

        # Check for permission dialog
        if any(kw in all_text for kw in ["allow alone to", "grant permission", "while using the app", "deny", "allow access"]):
            return "permission_dialog", 0.95

        # Check for generic dialog
        dialog_elements = [el for el in elements if el.type == "dialog"]
        if dialog_elements or ("cancel" in all_text and ("ok" in all_text or "confirm" in all_text or "dismiss" in all_text)):
            if len(elements) < 10:  # typically dialogs have fewer elements than full screens
                return "dialog", 0.92

        # Check for login screen
        if any(kw in all_text for kw in ["sign in", "log in", "enter password", "forgot password", "username"]):
            has_input = any(el.type == "input" or el.editable for el in elements)
            if has_input:
                return "login", 0.94

        # Check for error state
        if any(kw in all_text for kw in ["something went wrong", "an error occurred", "failed to load", "network error", "try again"]):
            return "error", 0.93

        # Check for loading state
        if any(kw in all_text for kw in ["loading...", "please wait", "fetching data"]):
            return "loading", 0.90

        # Check for search results
        if any(kw in all_text for kw in ["results for", "search results", "filters", "sort by"]):
            return "search_results", 0.93

        # YouTube specific states
        if "youtube" in pkg:
            if any(kw in all_text for kw in ["subscribers", "subscribe", "views", "like", "share", "remix", "comments"]):
                return "video_player", 0.95
            if any(el.type == "list" for el in elements) or "results" in all_text or "filter" in all_text:
                return "search_results", 0.92

        # Check for active search input
        search_inputs = [el for el in elements if el.editable and ("search" in ((el.text or "") + (el.content_description or "") + (el.resource_id or "")).lower())]
        if search_inputs:
            return "search", 0.91

        # Check for settings screen
        if "settings" in pkg or ("settings" in all_text and any(el.type == "switch" for el in elements)):
            return "settings", 0.94

        # Check for chat screen
        if any(kw in all_text for kw in ["type a message", "send message", "chat"]) or "messaging" in pkg or "whatsapp" in pkg:
            return "chat", 0.93

        # Check for home screen / launcher
        if "launcher" in pkg or "home" in pkg:
            return "home", 0.95

        # Check for form
        editable_count = sum(1 for el in elements if el.editable or el.type == "input")
        if editable_count >= 2:
            return "form", 0.88

        # Fallback
        return "active_screen", 0.80
