"""
Stone 4.0 - Visual Grounding Engine
===================================
Maps natural-language user directives and queries to concrete UI elements on screen (Sections 12, 13, 15, 51).
Supports spatial references ('at the bottom', 'on top'), ordinals ('first result', 'second video'),
type matching ('search button', 'input field'), and ambiguity handling (Section 51).
"""

import re
from typing import List, Optional, Tuple, Dict, Any
from backend.stone.vision.models import UIElement, ScreenContext, VisualAction
from backend.stone.vision.schemas import CandidateElement, GroundElementResponse
from backend.stone.vision.coordinate_mapper import CoordinateMapper
from backend.stone.vision.layout_analyzer import LayoutAnalyzer

ORDINAL_MAP = {
    "first": 0, "1st": 0, "second": 1, "2nd": 1, "third": 2, "3rd": 2,
    "fourth": 3, "4th": 3, "fifth": 4, "5th": 4, "last": -1
}


class VisualGroundingEngine:
    """Connects user language instructions to specific UI elements."""

    def __init__(self, coordinate_mapper: Optional[CoordinateMapper] = None):
        self.coord_mapper = coordinate_mapper or CoordinateMapper()

    def ground(
        self,
        query: str,
        context: ScreenContext,
        action_type: str = "click"
    ) -> GroundElementResponse:
        """
        Grounds user query against elements in ScreenContext.
        """
        q = (query or "").strip().lower()
        # Strip common instruction prefixes like 'tap', 'click', 'press', 'where is', 'find'
        clean_target = re.sub(r"^(?:tap|click|press|open|select|where is|find|go to)\s+(?:the\s+)?", "", q)
        clean_target = clean_target.rstrip("?.!").strip()

        candidates: List[CandidateElement] = []

        # 1. Check for ordinal queries like "second result", "first video", "first item"
        ordinal_idx = None
        for word, idx in ORDINAL_MAP.items():
            if re.search(r"\b" + word + r"\b", q):
                ordinal_idx = idx
                break

        if ordinal_idx is not None:
            ordered_items = LayoutAnalyzer.extract_ordered_items(context.elements, q)
            if ordered_items:
                target_elem = None
                if ordinal_idx == -1:
                    target_elem = ordered_items[-1]
                elif 0 <= ordinal_idx < len(ordered_items):
                    target_elem = ordered_items[ordinal_idx]

                if target_elem:
                    score = 0.94
                    reason = f"Matched ordinal index '{ordinal_idx + 1 if ordinal_idx >= 0 else 'last'}' among visible content items."
                    candidates.append(CandidateElement(element=target_elem, score=score, reason=reason))

        # 2. Check spatial indicators: "bottom", "top", "header"
        is_bottom = "bottom" in q
        is_top = "top" in q

        # 3. Match against elements by text, contentDescription, resource_id, and type
        for el in context.elements:
            t = (el.text or "").strip().lower()
            d = (el.content_description or "").strip().lower()
            res = (el.resource_id or "").strip().lower()

            score = 0.0
            reasons = []

            # Exact text or content description match
            if clean_target and (clean_target == t or clean_target == d):
                score = 0.96
                reasons.append(f"Exact match on '{clean_target}'")
            elif clean_target and (clean_target in t or clean_target in d):
                score = 0.88
                reasons.append(f"Substring match on '{clean_target}'")
            elif any(w in t or w in d for w in clean_target.split() if len(w) > 2):
                score = 0.78
                reasons.append(f"Partial keyword match on '{clean_target}'")

            # Check resource_id matching
            if clean_target and clean_target in res:
                score = max(score, 0.82)
                reasons.append(f"Matched resource id '{el.resource_id}'")

            # Type bonus
            if "button" in q and (el.type == "button" or el.clickable):
                score += 0.05
            if "search" in q and ("search" in t or "search" in d or "search" in res):
                score = max(score, 0.95)
                reasons.append("Search intent match")
            if ("input" in q or "box" in q or "field" in q) and (el.editable or el.type == "input"):
                score = max(score, 0.92)
                reasons.append("Input field match")

            # Spatial bonus/penalty
            if is_bottom:
                if el.top > int(context.height * 0.7):
                    score += 0.1
                else:
                    score -= 0.1
            if is_top:
                if el.bottom < int(context.height * 0.3):
                    score += 0.1
                else:
                    score -= 0.1

            score = min(score, 1.0)
            if score >= 0.70:
                candidates.append(CandidateElement(
                    element=el,
                    score=round(score, 2),
                    reason=", ".join(reasons) or "Semantic element match"
                ))

        # Sort candidates descending by score
        candidates.sort(key=lambda c: c.score, reverse=True)

        # 4. Ambiguity Detection (Section 51):
        # E.g. 3 buttons named "Continue" with identical/near-identical scores
        if len(candidates) >= 2:
            top_cand = candidates[0]
            second_cand = candidates[1]
            top_text = (top_cand.element.text or top_cand.element.content_description or "").strip().lower()
            second_text = (second_cand.element.text or second_cand.element.content_description or "").strip().lower()

            if top_text and top_text == second_text and abs(top_cand.score - second_cand.score) < 0.05:
                # Ambiguous! Do not randomly tap
                label = top_cand.element.text or top_cand.element.content_description or "action"
                return GroundElementResponse(
                    session_id=context.screen_id,
                    query=query,
                    selected_element=None,
                    target_coordinates=None,
                    action=None,
                    confidence=top_cand.score,
                    candidates=candidates[:5],
                    clarification_needed=True,
                    clarification_prompt=f"Which “{label}” button do you mean? There are multiple on your screen."
                )

        if not candidates:
            return GroundElementResponse(
                session_id=context.screen_id,
                query=query,
                selected_element=None,
                target_coordinates=None,
                action=None,
                confidence=0.0,
                candidates=[],
                clarification_needed=False,
                clarification_prompt="Target element could not be found on the screen."
            )

        best_candidate = candidates[0]
        selected_elem = best_candidate.element
        cx, cy = self.coord_mapper.get_element_center(selected_elem)

        action = VisualAction(
            action=action_type,
            target_element_id=selected_elem.id,
            x=cx,
            y=cy,
            confidence=best_candidate.score,
            reason=best_candidate.reason,
            screen_id=context.screen_id
        )

        return GroundElementResponse(
            session_id=context.screen_id,
            query=query,
            selected_element=selected_elem,
            target_coordinates=(cx, cy),
            action=action,
            confidence=best_candidate.score,
            candidates=candidates[:5],
            clarification_needed=False,
            clarification_prompt=None
        )
