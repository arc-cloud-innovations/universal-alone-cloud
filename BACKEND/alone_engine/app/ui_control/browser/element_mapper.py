"""
ALONE Dynamic UI Control Engine - Browser Element Mapper
Dynamically maps natural language targets (e.g. 'search textbox', 'first video', 'play button')
to discovered DOM elements without hardcoded website schemas.
"""

import re
from typing import List, Optional
from app.ui_control.action_primitives import UIElement
from app.utils.logger import get_logger

logger = get_logger("ui_control.browser.element_mapper")


class BrowserElementMapper:
    """Matches semantic natural language targets against observed DOM elements."""

    @classmethod
    def find_matching_element(cls, target_query: str, elements: List[UIElement]) -> Optional[UIElement]:
        if not elements:
            return None

        query_lower = target_query.strip().lower()
        logger.debug(f"Mapping semantic target '{query_lower}' against {len(elements)} elements")

        # 1. Search field detection
        if any(term in query_lower for term in ["search", "find", "query", "search box", "search textbox", "input"]):
            for el in elements:
                # Direct input/textbox/search role check
                if el.tag in ["input", "textarea"] or el.role in ["search", "textbox", "searchbox"]:
                    label_haystack = f"{el.name} {el.label}".lower()
                    if any(s in label_haystack for s in ["search", "find", "query"]) or el.tag == "input":
                        return el

        # 2. Ordinal / Index video selection (e.g. "first video", "second result", "1st video")
        index_match = re.search(r'\b(first|1st|second|2nd|third|3rd|fourth|4th|fifth|5th)\b', query_lower)
        target_index = 0
        if index_match:
            word = index_match.group(1)
            if word in ["first", "1st"]: target_index = 0
            elif word in ["second", "2nd"]: target_index = 1
            elif word in ["third", "3rd"]: target_index = 2
            elif word in ["fourth", "4th"]: target_index = 3
            elif word in ["fifth", "5th"]: target_index = 4

        if "video" in query_lower or "result" in query_lower:
            candidates = [
                el for el in elements 
                if el.tag == "a" and el.metadata.get("href", "") and (
                    "watch?v=" in el.metadata.get("href", "") or 
                    len(el.name) > 10
                )
            ]
            if candidates and target_index < len(candidates):
                return candidates[target_index]

        # 3. Play / Pause / Action button
        if any(term in query_lower for term in ["play", "pause", "resume"]):
            for el in elements:
                if el.tag in ["button", "video"] or el.role in ["button", "video"]:
                    label_haystack = f"{el.name} {el.label}".lower()
                    if any(t in label_haystack for t in ["play", "pause", "video"]):
                        return el

        # 4. Fuzzy text matching on element name or label
        for el in elements:
            name_lower = (el.name or "").lower()
            label_lower = (el.label or "").lower()
            if query_lower in name_lower or query_lower in label_lower:
                return el

        return None
