"""
ALONE Dynamic UI Control Engine - Dynamic Action Planner
Translates natural user intent + current UI state into safe sequences of generic primitive actions.
Uses semantic rules and Mistral AI reasoning without application-specific hardcoded functions.
"""

import re
import json
from typing import List, Dict, Any, Optional
from app.ui_control.models import UIActionType, PrimitiveAction
from app.ui_control.context import UIContext
from app.ui_control.screen_observer import ScreenObserver
from app.ui_control.ui_understanding import UIUnderstandingEngine
from app.utils.logger import get_logger

logger = get_logger("ui_control.action_planner")


class ActionPlanner:
    """Generates dynamic primitive action sequences from user intent and current UI context."""

    @classmethod
    def plan(cls, user_intent: str, context: Optional[UIContext] = None) -> List[PrimitiveAction]:
        clean = user_intent.strip()
        lower = clean.lower()
        ctx = context or UIContext()
        actions: List[PrimitiveAction] = []

        logger.info(f"ActionPlanner synthesizing plan for: '{clean}' in app '{ctx.active_application}'")

        # 0. Cancellation command
        if lower in ["stop", "cancel", "alone stop", "alone cancel this task", "abort"]:
            return []

        # 1. Screen Learning / Command Discovery Intent
        if any(kw in lower for kw in [
            "learn how to control", "learn to control", "learn screen", "learn window",
            "create commands", "create the commands", "learn commands", "what can i do"
        ]):
            from app.ui_control.screen_learner import ScreenLearner
            learned = ScreenLearner.learn_screen_features(ctx)
            actions.append(PrimitiveAction(
                action_type=UIActionType.OBSERVE,
                reasoning=f"Inspected {ctx.active_application} for interactive tools"
            ))
            actions.append(PrimitiveAction(
                action_type=UIActionType.VERIFY,
                target=ctx.active_application,
                parameters={"guide": learned.get("message", "")},
                reasoning=f"Learned screen features: {learned.get('message')}"
            ))
            return actions

        # 2. Navigation / Launch application or URL
        # e.g., "Open Chrome and search YouTube for Flutter tutorials"
        if ("chrome" in lower or "browser" in lower) and not ctx.is_browser:
            actions.append(PrimitiveAction(
                action_type=UIActionType.OPEN_APPLICATION,
                target="Google Chrome",
                reasoning="Activate Google Chrome browser"
            ))
            actions.append(PrimitiveAction(action_type=UIActionType.WAIT, parameters={"seconds": 0.8}))
            actions.append(PrimitiveAction(action_type=UIActionType.OBSERVE, reasoning="Observe launched application"))

        if "youtube" in lower:
            if not ctx.url or "youtube.com" not in ctx.url:
                actions.append(PrimitiveAction(
                    action_type=UIActionType.OPEN_URL,
                    target="https://www.youtube.com",
                    reasoning="Navigate to YouTube"
                ))
                actions.append(PrimitiveAction(action_type=UIActionType.WAIT, parameters={"seconds": 1.2}))
                actions.append(PrimitiveAction(action_type=UIActionType.OBSERVE, reasoning="Observe YouTube interface"))

        # 3. Dynamic Search Queries
        # e.g. "search for Flutter tutorials", "find AI agents", "search Python in YouTube"
        search_match = re.search(r'\b(search\s+(for\s+|in\s+|on\s+)?|find\s+)(?P<query>[^,\.]+)', lower)
        has_item_click = any(kw in lower for kw in ["first video", "first result", "open the first", "play the first", "1st video"])

        if search_match:
            raw_query = search_match.group("query").strip()
            # Strip trailing verbs if composite command (e.g. "search for Flutter tutorials and play the first video")
            raw_query = re.split(r'\b(and|then|play|open)\b', raw_query)[0].strip()
            query = re.sub(r'\b(in|on)?\s*(youtube|chrome|app\s*store|safari|google|this\s+screen)\b', '', raw_query).strip()
            query = re.sub(r'^(for|about|in|on)\s+', '', query, flags=re.IGNORECASE).strip()

            if query and query.lower() not in ["for", "in", "on", "about"]:
                actions.extend([
                    PrimitiveAction(action_type=UIActionType.OBSERVE, reasoning="Inspect UI for search input"),
                    PrimitiveAction(action_type=UIActionType.FIND, target="search textbox", reasoning="Locate search field"),
                    PrimitiveAction(action_type=UIActionType.FOCUS, target="search textbox", reasoning="Focus search field"),
                    PrimitiveAction(action_type=UIActionType.TYPE, target="search textbox", value=query, reasoning=f"Type '{query}'"),
                    PrimitiveAction(action_type=UIActionType.KEYPRESS, target="enter", reasoning="Submit search query"),
                    PrimitiveAction(action_type=UIActionType.WAIT, parameters={"seconds": 1.2}),
                    PrimitiveAction(action_type=UIActionType.OBSERVE, reasoning="Observe search results page"),
                    PrimitiveAction(action_type=UIActionType.VERIFY, target=query, reasoning="Verify search results displayed")
                ])

        # 4. Item Selection / Video Playback (can be chained or standalone)
        if has_item_click or any(term in lower for term in ["first video", "1st video", "first result", "open first", "play first", "relevant one"]):
            actions.extend([
                PrimitiveAction(action_type=UIActionType.OBSERVE, reasoning="Inspect active window for results"),
                PrimitiveAction(action_type=UIActionType.FIND, target="first video", reasoning="Locate first relevant item"),
                PrimitiveAction(action_type=UIActionType.CLICK, target="first video", reasoning="Click first relevant item"),
                PrimitiveAction(action_type=UIActionType.WAIT, parameters={"seconds": 1.5}),
                PrimitiveAction(action_type=UIActionType.OBSERVE, reasoning="Observe target item page"),
                PrimitiveAction(action_type=UIActionType.VERIFY, target="video playback", reasoning="Verify item loaded")
            ])
            return actions

        if actions:
            return actions

        # 5. Scrolling
        if "scroll" in lower or "move down" in lower or "page down" in lower or "move up" in lower:
            direction = "up" if "up" in lower else "down"
            actions.append(PrimitiveAction(
                action_type=UIActionType.SCROLL,
                target=direction,
                reasoning=f"Scroll {direction} on current screen"
            ))
            actions.append(PrimitiveAction(action_type=UIActionType.OBSERVE, reasoning="Observe screen after scroll"))
            return actions

        # 6. Context-Dependent "Click that" / Pronoun Resolution
        if lower in ["click that", "press that", "select that", "open that", "click it", "open it"]:
            # Resolve "that" using currently focused or primary candidate
            target_desc = "focused element"
            if ctx.observed_elements:
                focused = next((el for el in ctx.observed_elements if el.focused), None)
                if focused:
                    target_desc = focused.name or focused.label or focused.role
                else:
                    target_desc = ctx.observed_elements[0].name or ctx.observed_elements[0].role

            actions.extend([
                PrimitiveAction(action_type=UIActionType.OBSERVE, reasoning="Observe active window"),
                PrimitiveAction(action_type=UIActionType.FIND, target=target_desc, reasoning=f"Resolve 'that' to '{target_desc}'"),
                PrimitiveAction(action_type=UIActionType.CLICK, target=target_desc, reasoning=f"Click '{target_desc}'"),
                PrimitiveAction(action_type=UIActionType.VERIFY, target=target_desc, reasoning="Verify click")
            ])
            return actions

        # 7. Navigation Back / Forward / Refresh
        if "go back" in lower or "back page" in lower or "previous page" in lower:
            actions.append(PrimitiveAction(action_type=UIActionType.BACK, reasoning="Navigate back"))
            actions.append(PrimitiveAction(action_type=UIActionType.OBSERVE, reasoning="Observe previous page"))
            return actions
        if "go forward" in lower or "next page" in lower:
            actions.append(PrimitiveAction(action_type=UIActionType.FORWARD, reasoning="Navigate forward"))
            actions.append(PrimitiveAction(action_type=UIActionType.OBSERVE, reasoning="Observe next page"))
            return actions
        if "refresh" in lower or "reload" in lower:
            actions.append(PrimitiveAction(action_type=UIActionType.REFRESH, reasoning="Reload page"))
            actions.append(PrimitiveAction(action_type=UIActionType.OBSERVE, reasoning="Observe reloaded page"))
            return actions

        # 8. Media Play / Pause
        if lower in ["play", "play video", "resume"]:
            actions.append(PrimitiveAction(action_type=UIActionType.KEYPRESS, target="space", reasoning="Toggle playback"))
            return actions
        if lower in ["pause", "freeze"]:
            actions.append(PrimitiveAction(action_type=UIActionType.KEYPRESS, target="space", reasoning="Pause playback"))
            return actions

        # 9. Generic Click / Select
        click_match = re.search(r'\b(click|press|select|open)\s+(the\s+)?(?P<target>[a-zA-Z0-9_\- ]+)', lower)
        if click_match:
            target_name = click_match.group("target").strip()
            actions.extend([
                PrimitiveAction(action_type=UIActionType.OBSERVE, reasoning="Observe active window"),
                PrimitiveAction(action_type=UIActionType.FIND, target=target_name, reasoning=f"Find '{target_name}'"),
                PrimitiveAction(action_type=UIActionType.CLICK, target=target_name, reasoning=f"Click '{target_name}'"),
                PrimitiveAction(action_type=UIActionType.VERIFY, target=target_name, reasoning=f"Verify click on '{target_name}'")
            ])
            return actions

        # 10. Mistral AI Dynamic Planning for Arbitrary Novel Applications/Screens
        ai_actions = cls._plan_with_mistral(clean, ctx)
        if ai_actions:
            return ai_actions

        # Default fallback
        actions.append(PrimitiveAction(action_type=UIActionType.OBSERVE, reasoning="Observe active interface"))
        return actions

    @classmethod
    def _plan_with_mistral(cls, user_intent: str, context: UIContext) -> Optional[List[PrimitiveAction]]:
        """Uses Mistral AI to inspect the active window elements and synthesize primitive actions."""
        try:
            from app.ai.brain import get_ai_provider
            ai = get_ai_provider("mistral")
            elems_desc = []
            for el in context.observed_elements[:25]:
                role = el.role or "element"
                name = el.name or el.label or ""
                elems_desc.append(f"- {role}: '{name}'")
            elems_text = "\n".join(elems_desc) if elems_desc else "No explicit accessibility elements exposed."

            prompt = (
                "You are ALONE's Dynamic Screen Action Planner powered by Mistral AI.\n"
                f"Currently Opened Window Screen:\n"
                f"- Application: {context.active_application}\n"
                f"- Window Title: {context.window_title}\n"
                f"- Is Browser: {context.is_browser} (URL: {context.url})\n"
                f"- Visible Elements:\n{elems_text}\n\n"
                f'User Command: "{user_intent}"\n\n'
                "Determine the exact sequence of safe primitive actions to accomplish this user command.\n"
                "Allowed action types:\n"
                "- FIND (target: element description)\n"
                "- CLICK (target: element)\n"
                "- TYPE (target: element, value: text to type)\n"
                "- FOCUS (target: element)\n"
                "- KEYPRESS (target: key e.g. enter, space, tab, escape)\n"
                "- SCROLL (target: down or up)\n"
                "- WAIT (parameters: {'seconds': 1.0})\n"
                "- OPEN_URL (target: url)\n"
                "- OPEN_APPLICATION (target: app name)\n"
                "- VERIFY (target: expected result)\n\n"
                "Respond with ONLY a JSON array of actions:\n"
                '[\n'
                '  {"action_type": "FIND", "target": "element_name", "reasoning": "reason"},\n'
                '  {"action_type": "CLICK", "target": "element_name", "reasoning": "reason"}\n'
                ']'
            )

            raw = ai.generate(prompt)
            if not raw:
                return None

            clean = raw.strip()
            if clean.startswith("```"):
                clean = clean.split("\n", 1)[1]
                if clean.endswith("```"):
                    clean = clean.rsplit("```", 1)[0]
                clean = clean.strip()

            parsed = json.loads(clean)
            if isinstance(parsed, list) and len(parsed) > 0:
                result_actions = []
                for item in parsed:
                    act_str = item.get("action_type", "").upper()
                    try:
                        act_type = UIActionType(act_str)
                    except ValueError:
                        continue
                    result_actions.append(PrimitiveAction(
                        action_type=act_type,
                        target=item.get("target"),
                        value=item.get("value"),
                        parameters=item.get("parameters", {}),
                        reasoning=item.get("reasoning", "")
                    ))
                if result_actions:
                    logger.info(f"Mistral planned {len(result_actions)} actions for '{user_intent}'")
                    return result_actions
        except Exception as e:
            logger.warning(f"Mistral dynamic action planning notice: {e}")
        return None


# Backward compatibility alias
DynamicUIPlanner = ActionPlanner
