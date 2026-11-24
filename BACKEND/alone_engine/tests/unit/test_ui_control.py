"""
Unit tests for ALONE Dynamic UI Control Engine
Verifies observation, dynamic planning, primitive action execution, verification, recovery, and security.
"""

import pytest
from app.ui_control.action_primitives import (
    UIActionType, PrimitiveAction, ActionResult, UIElement, ElementBounds
)
from app.ui_control.context import UIContext
from app.ui_control.observer import UIObserver
from app.ui_control.element_finder import ElementFinder
from app.ui_control.planner import DynamicUIPlanner
from app.ui_control.action_executor import ActionExecutor
from app.ui_control.verifier import UIVerifier
from app.ui_control.recovery import UIRecoveryManager
from app.ui_control.controller import DynamicUIControlEngine
from app.ui_control.browser.element_mapper import BrowserElementMapper


def test_ui_element_and_bounds_creation():
    bounds = ElementBounds(x=100, y=200, width=300, height=40)
    elem = UIElement(
        id="search_box",
        role="textbox",
        name="Search",
        label="Search YouTube",
        bounds=bounds,
        actions=["type", "focus"]
    )
    assert elem.id == "search_box"
    assert elem.role == "textbox"
    assert elem.bounds.x == 100
    assert elem.bounds.width == 300
    assert "type" in elem.actions


def test_ui_context_memory():
    ctx = UIContext()
    elem = UIElement(id="btn_1", role="button", name="Submit")
    ctx.remember_element("submit_btn", elem)
    
    recalled = ctx.recall_element("submit_btn")
    assert recalled is not None
    assert recalled.name == "Submit"

    ctx.clear_memory()
    assert ctx.recall_element("submit_btn") is None


def test_browser_element_mapper_search_field():
    elements = [
        UIElement(id="logo", role="link", name="YouTube Home"),
        UIElement(id="search_input", tag="input", role="textbox", name="", label="Search", placeholder="Search"),
        UIElement(id="search_btn", role="button", name="Search")
    ]
    matched = BrowserElementMapper.find_matching_element("search textbox", elements)
    assert matched is not None
    assert matched.id == "search_input"


def test_browser_element_mapper_ordinal_video():
    elements = [
        UIElement(id="v1", tag="a", role="link", name="Python AI Agents Complete Course 2026", metadata={"href": "https://youtube.com/watch?v=123"}),
        UIElement(id="v2", tag="a", role="link", name="Building JARVIS in Python", metadata={"href": "https://youtube.com/watch?v=456"}),
    ]
    first = BrowserElementMapper.find_matching_element("open the first video", elements)
    assert first is not None
    assert first.id == "v1"

    second = BrowserElementMapper.find_matching_element("open the 2nd video", elements)
    assert second is not None
    assert second.id == "v2"


def test_dynamic_ui_planner_youtube_search():
    ctx = UIContext(active_application="Finder", is_browser=False)
    actions = DynamicUIPlanner.plan("open Chrome and search YouTube for Python tutorials", ctx)
    
    action_types = [a.action_type for a in actions]
    assert UIActionType.OPEN_APPLICATION in action_types
    assert UIActionType.OPEN_URL in action_types
    assert UIActionType.FIND in action_types
    assert UIActionType.FOCUS in action_types
    assert UIActionType.TYPE in action_types
    assert UIActionType.KEYPRESS in action_types
    assert UIActionType.VERIFY in action_types

    # Find the TYPE action
    type_act = next(a for a in actions if a.action_type == UIActionType.TYPE)
    assert "python tutorials" in type_act.value.lower()


def test_dynamic_ui_planner_scrolling_and_navigation():
    ctx = UIContext(active_application="Google Chrome", is_browser=True, url="https://www.youtube.com")
    scroll_down = DynamicUIPlanner.plan("scroll down", ctx)
    assert len(scroll_down) >= 1
    assert scroll_down[0].action_type == UIActionType.SCROLL
    assert scroll_down[0].target == "down"

    back_plan = DynamicUIPlanner.plan("go back", ctx)
    assert len(back_plan) >= 1
    assert back_plan[0].action_type == UIActionType.BACK


def test_action_executor_high_risk_security_guard():
    ctx = UIContext()
    action = PrimitiveAction(action_type=UIActionType.TYPE, value="rm -rf /", target="terminal")
    res = ActionExecutor.execute_primitive(action, ctx)
    assert res.success is False
    assert res.error == "HIGH_RISK_CONFIRMATION_REQUIRED"


def test_ui_verifier():
    pre = UIContext(active_application="Finder")
    post = UIContext(active_application="Google Chrome")
    res = UIVerifier.verify_action(
        action_type=UIActionType.OPEN_APPLICATION,
        expected_target="Chrome",
        pre_context=pre,
        post_context=post,
        execution_result=True
    )
    assert res.success is True
    assert "Google Chrome" in res.message


def test_dynamic_ui_control_engine_facade():
    engine = DynamicUIControlEngine()
    # Mock planning with scroll action which is non-destructive
    res = engine.handle_request("scroll down")
    assert "success" in res
    assert res["steps_executed"] >= 1
