"""
ALONE Dynamic UI Control Engine - macOS Accessibility Element Models
"""

from typing import Dict, Any, Optional
from app.ui_control.action_primitives import UIElement, ElementBounds


class MacOSElementMapper:
    """Normalizes raw macOS Accessibility attributes into standard UIElement models."""

    ROLE_MAP = {
        "AXButton": "button",
        "AXTextField": "textbox",
        "AXTextArea": "textarea",
        "AXStaticText": "text",
        "AXLink": "link",
        "AXImage": "image",
        "AXGroup": "group",
        "AXScrollArea": "scrollarea",
        "AXPopUpButton": "select",
        "AXCheckBox": "checkbox",
        "AXRadioButton": "radio",
        "AXTabGroup": "tabgroup",
        "AXMenuItem": "menuitem",
        "AXMenu": "menu",
        "AXWindow": "window"
    }

    @classmethod
    def from_ax_dict(cls, data: Dict[str, Any]) -> UIElement:
        ax_role = data.get("role", "AXUnknown")
        normalized_role = cls.ROLE_MAP.get(ax_role, ax_role.replace("AX", "").lower())
        
        name = data.get("title") or data.get("name") or data.get("description") or ""
        label = data.get("help") or data.get("placeholder") or data.get("description") or ""
        value = data.get("value")
        
        bounds = None
        if "position" in data and "size" in data:
            pos = data.get("position", [0, 0])
            size = data.get("size", [0, 0])
            bounds = ElementBounds(
                x=float(pos[0]) if len(pos) > 0 else 0.0,
                y=float(pos[1]) if len(pos) > 1 else 0.0,
                width=float(size[0]) if len(size) > 0 else 0.0,
                height=float(size[1]) if len(size) > 1 else 0.0
            )

        actions = data.get("actions", [])
        if not actions:
            actions = ["click"] if normalized_role in ["button", "link", "menuitem"] else ["type", "focus"]

        return UIElement(
            id=data.get("id") or f"{normalized_role}_{name[:16]}",
            role=normalized_role,
            name=str(name).strip(),
            label=str(label).strip(),
            value=str(value) if value is not None else None,
            enabled=bool(data.get("enabled", True)),
            visible=bool(data.get("visible", True)),
            focused=bool(data.get("focused", False)),
            bounds=bounds,
            actions=actions,
            selector=data.get("path")
        )
