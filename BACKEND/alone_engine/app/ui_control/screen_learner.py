"""
ALONE Dynamic UI Control Engine - Screen Command Learner
Uses Mistral AI to observe opened window screens, discover available tools and features,
and synthesize persistent voice commands to operate and control those tools.
"""

import os
import json
import time
from typing import Dict, Any, List, Optional
from app.ui_control.context import UIContext
from app.ui_control.action_primitives import UIActionType, PrimitiveAction
from app.ai.brain import get_ai_provider
from app.utils.logger import get_logger

logger = get_logger("ui_control.screen_learner")


class ScreenLearner:
    """Discovers, synthesizes, and manages learned commands for opened macOS window screens."""

    STORAGE_FILE = os.path.join(
        os.path.dirname(os.path.dirname(os.path.dirname(__file__))),
        "data", "learned_screen_commands.json"
    )

    _cache: Dict[str, Dict[str, Any]] = {}
    _loaded: bool = False

    @classmethod
    def _ensure_loaded(cls) -> None:
        if cls._loaded:
            return
        os.makedirs(os.path.dirname(cls.STORAGE_FILE), exist_ok=True)
        if os.path.exists(cls.STORAGE_FILE):
            try:
                with open(cls.STORAGE_FILE, "r", encoding="utf-8") as f:
                    cls._cache = json.load(f)
            except Exception as e:
                logger.warning(f"Error loading learned screen commands: {e}")
                cls._cache = {}
        cls._loaded = True

    @classmethod
    def _save_cache(cls) -> None:
        try:
            os.makedirs(os.path.dirname(cls.STORAGE_FILE), exist_ok=True)
            with open(cls.STORAGE_FILE, "w", encoding="utf-8") as f:
                json.dump(cls._cache, f, indent=2)
        except Exception as e:
            logger.warning(f"Error saving learned screen commands: {e}")

    @classmethod
    def learn_screen_features(cls, context: UIContext) -> Dict[str, Any]:
        """Analyzes the currently opened window screen using Mistral AI and creates commands to control it."""
        cls._ensure_loaded()

        app_name = context.active_application or "Active Window"
        window_title = context.window_title or ""
        url = context.url or ""
        is_browser = context.is_browser

        logger.info(f"ScreenLearner: Learning tools & features for opened window screen '{app_name}'")

        # Compile elements summary for Mistral
        elems_list = []
        for el in context.observed_elements[:25]:
            role = el.role or "element"
            name = el.name or el.label or ""
            val = f" value='{el.value}'" if el.value else ""
            elems_list.append(f"- {role}: '{name}'{val}")
        elems_text = "\n".join(elems_list) if elems_list else "Standard macOS window controls (search, scroll, click, navigation)."

        prompt = (
            f"You are ALONE's Autonomous Screen Learning Brain powered by Mistral AI.\n"
            f"You are analyzing an opened window screen on the user's macOS device:\n"
            f"Application: {app_name}\n"
            f"Window Title: {window_title}\n"
            f"Is Browser: {is_browser} (URL: {url})\n"
            f"Detected UI Controls & Elements:\n{elems_text}\n\n"
            "TASK:\n"
            "1. Identify the core interactive tools and features available on this opened window screen.\n"
            "2. Synthesize 4 to 7 natural voice commands that the user can speak to operate those tools and features.\n"
            "3. Format your response strictly as valid JSON with no markdown backticks:\n"
            "{\n"
            '  "summary": "Short 1-sentence description of the opened screen",\n'
            '  "features": ["feature 1", "feature 2", "feature 3"],\n'
            '  "learned_commands": [\n'
            '     {"phrase": "search for [query]", "action_type": "FIND_AND_TYPE", "target": "search", "description": "Search on this screen"},\n'
            '     {"phrase": "click first item", "action_type": "CLICK", "target": "first item", "description": "Select the top result"},\n'
            '     {"phrase": "scroll down", "action_type": "SCROLL", "target": "down", "description": "Scroll the view"}\n'
            '  ],\n'
            '  "user_guide": "A concise friendly 2-sentence response explaining what tools were learned and 3 sample commands the user can say right now."\n'
            "}"
        )

        ai = get_ai_provider("mistral")
        raw_resp = ai.generate(prompt)

        parsed_data = None
        if raw_resp:
            try:
                clean = raw_resp.strip()
                if clean.startswith("```"):
                    clean = clean.split("\n", 1)[1]
                    if clean.endswith("```"):
                        clean = clean.rsplit("```", 1)[0]
                    clean = clean.strip()
                parsed_data = json.loads(clean)
            except Exception as e:
                logger.warning(f"Failed to parse Mistral screen learning output: {e}. Raw: {raw_resp[:200]}")

        if not parsed_data or not isinstance(parsed_data, dict):
            # Deterministic fallback based on app type
            if "store" in app_name.lower():
                parsed_data = {
                    "summary": f"Mac App Store catalog and download interface.",
                    "features": ["App Search", "Top Charts Selection", "Category Browsing", "App Installation"],
                    "learned_commands": [
                        {"phrase": "search in App Store for [query]", "action_type": "FIND_AND_TYPE", "target": "search", "description": "Search apps"},
                        {"phrase": "click first option", "action_type": "CLICK", "target": "first option", "description": "Open first app"},
                        {"phrase": "scroll down", "action_type": "SCROLL", "target": "down", "description": "Browse more apps"},
                        {"phrase": "go back", "action_type": "BACK", "target": "back", "description": "Go to previous screen"}
                    ],
                    "user_guide": f"I learned how to control {app_name}. You can say 'search for Xcode', 'click first option', or 'scroll down'."
                }
            elif is_browser or "youtube" in window_title.lower():
                parsed_data = {
                    "summary": f"Web browser screen viewing {window_title or 'web page'}.",
                    "features": ["Video/Web Search", "Result Selection", "Playback Control (Play/Pause)", "Page Navigation"],
                    "learned_commands": [
                        {"phrase": "search for [query]", "action_type": "FIND_AND_TYPE", "target": "search", "description": "Search videos or web"},
                        {"phrase": "click first video", "action_type": "CLICK", "target": "first video", "description": "Play first result"},
                        {"phrase": "pause", "action_type": "KEYPRESS", "target": "k", "description": "Pause video"},
                        {"phrase": "play", "action_type": "KEYPRESS", "target": "k", "description": "Resume video"},
                        {"phrase": "scroll down", "action_type": "SCROLL", "target": "down", "description": "Scroll page"}
                    ],
                    "user_guide": f"I learned how to control {app_name}. You can say 'search for Telugu movies', 'click first option', 'pause', or 'scroll down'."
                }
            else:
                parsed_data = {
                    "summary": f"Active window screen: {app_name}.",
                    "features": ["Window Search", "Item Selection", "Scrolling", "Window Focus"],
                    "learned_commands": [
                        {"phrase": f"search in {app_name} for [query]", "action_type": "FIND_AND_TYPE", "target": "search", "description": "Search inside window"},
                        {"phrase": "click first item", "action_type": "CLICK", "target": "first item", "description": "Select first item"},
                        {"phrase": "scroll down", "action_type": "SCROLL", "target": "down", "description": "Scroll view"}
                    ],
                    "user_guide": f"I learned how to control {app_name}. You can say 'search in {app_name} for items', 'click first item', or 'scroll down'."
                }

        parsed_data["app_name"] = app_name
        parsed_data["window_title"] = window_title
        parsed_data["learned_at"] = time.time()

        # Save to cache
        key = app_name.lower().strip()
        cls._cache[key] = parsed_data
        cls._save_cache()

        guide = parsed_data.get("user_guide") or f"Learned commands to control {app_name}."
        return {
            "success": True,
            "app_name": app_name,
            "window_title": window_title,
            "summary": parsed_data.get("summary", ""),
            "features": parsed_data.get("features", []),
            "learned_commands": parsed_data.get("learned_commands", []),
            "message": guide
        }

    @classmethod
    def get_learned_profile(cls, app_name: str) -> Optional[Dict[str, Any]]:
        cls._ensure_loaded()
        return cls._cache.get(app_name.lower().strip())

    @classmethod
    def list_learned_screens(cls) -> List[Dict[str, Any]]:
        cls._ensure_loaded()
        return list(cls._cache.values())
