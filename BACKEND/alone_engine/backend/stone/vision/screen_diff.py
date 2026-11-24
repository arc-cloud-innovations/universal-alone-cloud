"""
Stone 4.0 - Screen Diff Engine
==============================
Computes semantic and structural differences between two consecutive screen states (Sections 21 & 23).
Answers questions like 'What changed?', 'Did the page open?', 'Did the search work?'.
"""

from typing import List, Set, Tuple
from backend.stone.vision.models import ScreenContext, ScreenDiff, UIElement


class ScreenDiffEngine:
    """Detects semantic UI differences between screen captures."""

    @classmethod
    def compare(cls, prev_context: ScreenContext, curr_context: ScreenContext) -> ScreenDiff:
        """Compares previous and current ScreenContext instances."""
        if not prev_context or not curr_context:
            return ScreenDiff(
                changed=True if curr_context else False,
                summary="Initial screen capture established." if curr_context else "No active screen.",
                confidence=1.0
            )

        # 1. Check if package or screen state changed
        state_transition = None
        if prev_context.package_name != curr_context.package_name:
            state_transition = f"App switched: {prev_context.app_name or prev_context.package_name} -> {curr_context.app_name or curr_context.package_name}"
        elif prev_context.screen_state != curr_context.screen_state:
            state_transition = f"{prev_context.screen_state} -> {curr_context.screen_state}"

        # 2. Check UI elements
        prev_signatures = {
            f"{el.type}:{el.text or ''}:{el.content_description or ''}:{el.resource_id or ''}": el
            for el in prev_context.elements
        }
        curr_signatures = {
            f"{el.type}:{el.text or ''}:{el.content_description or ''}:{el.resource_id or ''}": el
            for el in curr_context.elements
        }

        added_keys = set(curr_signatures.keys()) - set(prev_signatures.keys())
        removed_keys = set(prev_signatures.keys()) - set(curr_signatures.keys())

        added_elements = [curr_signatures[k] for k in added_keys]
        removed_elements = [prev_signatures[k] for k in removed_keys]

        # 3. Check visible text changes
        prev_texts = set(prev_context.visible_text)
        curr_texts = set(curr_context.visible_text)
        new_texts = list(curr_texts - prev_texts)

        changed = bool(state_transition or added_elements or removed_elements or new_texts)

        # Generate summary
        summary_parts = []
        if state_transition:
            summary_parts.append(f"Screen state transitioned ({state_transition}).")
        if added_elements:
            sample_labels = [el.text or el.content_description or el.type for el in added_elements[:3] if el.text or el.content_description]
            if sample_labels:
                summary_parts.append(f"New elements appeared: {', '.join(sample_labels)}.")
            else:
                summary_parts.append(f"{len(added_elements)} new UI elements appeared.")
        if removed_elements:
            summary_parts.append(f"{len(removed_elements)} previous elements disappeared.")
        if new_texts and not added_elements:
            summary_parts.append(f"New text visible: {', '.join(new_texts[:3])}.")

        if not changed:
            summary = "No noticeable visual or structural changes detected on the screen."
        else:
            summary = " ".join(summary_parts)

        return ScreenDiff(
            changed=changed,
            summary=summary,
            added_elements=added_elements,
            removed_elements=removed_elements,
            state_transition=state_transition,
            confidence=0.95
        )
