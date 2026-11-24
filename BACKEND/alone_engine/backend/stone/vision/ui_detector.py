"""
Stone 4.0 - UI Detector & Hierarchy Parser
==========================================
Parses Android Accessibility tree structures into normalized UIElement models (Sections 6 & 7).
"""

import re
from typing import List, Dict, Any, Optional
from backend.stone.vision.models import UIElement
from backend.stone.vision.privacy import ScreenPrivacyManager


class UIDetector:
    """Extracts, normalizes, and classifies UI elements from accessibility hierarchy."""

    @classmethod
    def infer_element_type(cls, class_name: str, clickable: bool, editable: bool, res_id: str) -> str:
        """Classifies the element type based on class name and accessibility traits."""
        cn = (class_name or "").lower()
        res = (res_id or "").lower()

        if editable or "edittext" in cn:
            return "input"
        if "checkbox" in cn:
            return "checkbox"
        if "radiobutton" in cn:
            return "radio"
        if "switch" in cn or "toggle" in cn:
            return "switch"
        if "imagebutton" in cn or ("button" in cn and "image" in cn):
            return "button"
        if "button" in cn or "btn" in res:
            return "button"
        if "imageview" in cn or "image" in cn:
            return "icon" if ("icon" in res or "icon" in cn) else "image"
        if "recyclerview" in cn or "listview" in cn:
            return "list"
        if "dialog" in cn or "alert" in cn:
            return "dialog"
        if "tab" in cn or "tabwidget" in cn:
            return "tab"
        if clickable:
            return "button"
        if "textview" in cn:
            return "text"
        if "cardview" in cn or "card" in res:
            return "card"
        if "viewgroup" in cn or "layout" in cn or "scrollview" in cn:
            return "container"

        return "unknown"

    @classmethod
    def parse_bounds(cls, raw_bounds: Any) -> Dict[str, int]:
        """Normalizes various bounds formats into {left, top, right, bottom} dict."""
        if isinstance(raw_bounds, dict):
            return {
                "left": int(raw_bounds.get("left", 0)),
                "top": int(raw_bounds.get("top", 0)),
                "right": int(raw_bounds.get("right", 0)),
                "bottom": int(raw_bounds.get("bottom", 0)),
            }
        elif isinstance(raw_bounds, str):
            # Parse Android bounds string like "[0,120][1080,240]"
            match = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", raw_bounds)
            if match:
                return {
                    "left": int(match.group(1)),
                    "top": int(match.group(2)),
                    "right": int(match.group(3)),
                    "bottom": int(match.group(4)),
                }
        return {"left": 0, "top": 0, "right": 0, "bottom": 0}

    @classmethod
    def parse_node(cls, node_data: Dict[str, Any], element_list: List[UIElement]) -> None:
        """Recursively parses an accessibility node and its children."""
        if not isinstance(node_data, dict):
            return

        # Check if sensitive node
        is_sensitive = ScreenPrivacyManager.is_sensitive_node(node_data)

        text = node_data.get("text")
        content_desc = node_data.get("contentDescription") or node_data.get("content_description")
        res_id = node_data.get("resourceId") or node_data.get("resource_id")
        class_name = node_data.get("className") or node_data.get("class_name") or ""
        clickable = bool(node_data.get("clickable", False))
        editable = bool(node_data.get("editable", False))
        enabled = bool(node_data.get("enabled", True))
        selected = bool(node_data.get("selected", False))
        focused = bool(node_data.get("focused", False))
        scrollable = bool(node_data.get("scrollable", False))
        bounds = cls.parse_bounds(node_data.get("bounds"))

        elem_type = cls.infer_element_type(class_name, clickable, editable, res_id or "")

        # If it has meaningful content or is interactive
        has_text = bool(text and text.strip())
        has_desc = bool(content_desc and content_desc.strip())
        is_interactive = clickable or editable or scrollable

        if has_text or has_desc or is_interactive or elem_type in ["button", "input", "image", "icon", "checkbox", "switch"]:
            elem = UIElement(
                type=elem_type,
                text="[REDACTED]" if is_sensitive else (text.strip() if text else None),
                content_description="[REDACTED]" if is_sensitive else (content_desc.strip() if content_desc else None),
                resource_id=res_id,
                bounds=bounds,
                clickable=clickable,
                editable=editable,
                enabled=enabled,
                selected=selected,
                focused=focused,
                scrollable=scrollable,
                confidence=1.0
            )
            # Redact if needed
            elem, _ = ScreenPrivacyManager.redact_element(elem)
            element_list.append(elem)

        # Recursively parse children
        children = node_data.get("children") or []
        for child in children:
            cls.parse_node(child, element_list)

    @classmethod
    def extract_elements(cls, raw_hierarchy: List[Dict[str, Any]]) -> List[UIElement]:
        """Extracts all UI elements from an Android accessibility tree."""
        elements: List[UIElement] = []
        if not raw_hierarchy:
            return elements

        for root in raw_hierarchy:
            cls.parse_node(root, elements)

        return elements
