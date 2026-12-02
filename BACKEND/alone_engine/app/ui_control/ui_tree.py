"""
ALONE Dynamic UI Control Engine - Structured UI Tree Builder
Constructs and queries hierarchical representations of visible UI elements
across macOS Accessibility, Browser DOM, and Computer Vision layers.
"""

from typing import List, Dict, Any, Optional
from app.ui_control.models import UIElement, UITree, UITreeNode, ElementBounds
from app.utils.logger import get_logger

logger = get_logger("ui_control.ui_tree")


class UITreeBuilder:
    """Builds and inspects structured UI Trees for active applications and windows."""

    INTERACTIVE_ROLES = {
        "button", "textbox", "searchfield", "link", "menuitem", "checkbox",
        "radiobutton", "tab", "combobox", "popover", "slider", "list",
        "video", "input", "textarea", "select"
    }

    @classmethod
    def build(
        cls,
        application: str,
        window_title: str,
        elements: List[UIElement],
        is_browser: bool = False,
        url: Optional[str] = None
    ) -> UITree:
        """Constructs a structured UITree from a flat or semi-hierarchical list of UI elements."""
        tree = UITree(
            application=application,
            window_title=window_title,
            is_browser=is_browser,
            url=url,
            elements=elements
        )

        # Create virtual root node representing the main window
        root_element = UIElement(
            id="root_window",
            role="window",
            name=window_title or application,
            label=application,
            enabled=True,
            visible=True
        )
        root_node = UITreeNode(element=root_element, children=[])

        # Cluster elements under root or parent containers if available
        nodes_by_id: Dict[str, UITreeNode] = {"root_window": root_node}
        for el in elements:
            node = UITreeNode(element=el, parent_id="root_window")
            if el.id:
                nodes_by_id[el.id] = node
            root_node.children.append(node)

        tree.root = root_node
        return tree

    @classmethod
    def get_interactive_elements(cls, tree: UITree) -> List[UIElement]:
        """Returns only interactive UI elements (inputs, buttons, links, clickable items)."""
        interactive: List[UIElement] = []
        for el in tree.elements:
            role_clean = (el.role or "").lower()
            if role_clean in cls.INTERACTIVE_ROLES or any(act in el.actions for act in ["click", "focus", "type"]):
                interactive.append(el)
        return interactive

    @classmethod
    def find_by_role_and_name(
        cls,
        tree: UITree,
        role: Optional[str] = None,
        name: Optional[str] = None
    ) -> List[UIElement]:
        """Queries the UI tree for elements matching role and/or partial name."""
        results: List[UIElement] = []
        target_role = (role or "").lower()
        target_name = (name or "").lower()

        for el in tree.elements:
            role_match = not target_role or (el.role and target_role in el.role.lower())
            name_match = not target_name or (
                target_name in (el.name or "").lower() or
                target_name in (el.label or "").lower() or
                target_name in (el.value or "").lower()
            )
            if role_match and name_match:
                results.append(el)
        return results

    @classmethod
    def to_compact_json(cls, tree: UITree, max_elements: int = 30) -> Dict[str, Any]:
        """Outputs a clean, standardized JSON format of the current window for AI reasoning."""
        elements_summary = []
        for el in tree.elements[:max_elements]:
            item: Dict[str, Any] = {
                "role": el.role or "element",
                "name": el.name or el.label or "",
                "enabled": el.enabled
            }
            if el.focused:
                item["focused"] = True
            if el.value:
                item["value"] = el.value[:50]
            if el.actions:
                item["actions"] = el.actions
            elements_summary.append(item)

        return {
            "application": tree.application,
            "window": tree.window_title,
            "is_browser": tree.is_browser,
            "url": tree.url,
            "elements": elements_summary
        }
