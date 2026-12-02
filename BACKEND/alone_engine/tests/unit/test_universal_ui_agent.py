"""
Unit tests for the Universal Open-Screen Control Agent.
Verifies UniversalUIAgent, UITreeBuilder, UIUnderstandingEngine, ActionPolicy,
TaskVerifier, and cancellation support without hardcoded application commands.
"""

import pytest
from app.ui_control.models import (
    UIElement, ElementBounds, UITree, UITreeNode, UIActionType,
    PrimitiveAction, TaskState, TaskProgress, ActionStatus
)
from app.ui_control.ui_tree import UITreeBuilder
from app.ui_control.ui_understanding import UIUnderstandingEngine
from app.ui_control.action_planner import ActionPlanner
from app.ui_control.context import UIContext
from app.agents.universal_ui_agent import UniversalUIAgent
from app.security.action_policy import ActionPolicy, RiskLevel
from app.security.permission_manager import PermissionManager
from app.verification.task_verifier import TaskVerifier


def test_ui_tree_builder_and_query():
    elements = [
        UIElement(id="search_box", role="textbox", name="Search", label="Search YouTube", enabled=True, visible=True),
        UIElement(id="search_btn", role="button", name="Search", enabled=True, visible=True),
        UIElement(id="video_1", role="video", name="Flutter Tutorial for Beginners", enabled=True, visible=True),
        UIElement(id="static_txt", role="text", name="Trending Videos", enabled=True, visible=True)
    ]
    tree = UITreeBuilder.build(
        application="Google Chrome",
        window_title="YouTube",
        elements=elements,
        is_browser=True,
        url="https://www.youtube.com"
    )

    assert tree.application == "Google Chrome"
    assert tree.window_title == "YouTube"
    assert len(tree.elements) == 4

    # Interactive elements filter
    interactive = UITreeBuilder.get_interactive_elements(tree)
    interactive_ids = [el.id for el in interactive]
    assert "search_box" in interactive_ids
    assert "search_btn" in interactive_ids
    assert "video_1" in interactive_ids
    assert "static_txt" not in interactive_ids

    # Query by role and name
    searched = UITreeBuilder.find_by_role_and_name(tree, role="textbox")
    assert len(searched) == 1
    assert searched[0].id == "search_box"


def test_ui_understanding_popups_and_search_field():
    elements = [
        UIElement(id="cookie_accept", role="button", name="Accept all cookies", enabled=True),
        UIElement(id="search_box", role="textbox", name="Search", label="Search query", enabled=True),
        UIElement(id="video_card", role="link", name="Flutter 2026 Complete Guide", metadata={"href": "watch?v=123"})
    ]
    tree = UITreeBuilder.build(
        application="Google Chrome",
        window_title="YouTube",
        elements=elements,
        is_browser=True
    )

    analysis = UIUnderstandingEngine.analyze_ui(tree)
    assert analysis["has_blocking_popup"] is True
    assert analysis["popup_dismiss_candidate"].id == "cookie_accept"
    assert analysis["search_field_visible"] is True
    assert analysis["search_field"].id == "search_box"


def test_ui_understanding_candidate_ranking():
    elements = [
        UIElement(id="v1", role="link", name="React Native vs Flutter", bounds=ElementBounds(x=100, y=300, width=200, height=50)),
        UIElement(id="v2", role="link", name="Flutter Tutorial for Beginners 2026", bounds=ElementBounds(x=100, y=100, width=200, height=50)),
        UIElement(id="btn_other", role="button", name="Settings", bounds=ElementBounds(x=10, y=10, width=50, height=30))
    ]

    # Target: "first Flutter video" -> should rank v2 highest (contains "Flutter" and is topmost Y=100)
    ranked = UIUnderstandingEngine.rank_candidates("first Flutter video", elements)
    assert len(ranked) >= 2
    top_candidate = ranked[0][1]
    assert top_candidate.id == "v2"


def test_action_policy_security_evaluations():
    # Safe action
    risk, msg = ActionPolicy.evaluate_risk(action_type="CLICK", target="Search Button")
    assert risk == RiskLevel.SAFE

    # Dangerous financial keyword
    risk, msg = ActionPolicy.evaluate_risk(action_type="CLICK", target="Confirm Purchase")
    assert risk == RiskLevel.DANGEROUS
    assert "purchase" in msg.lower()

    # Dangerous credential keyword
    risk, msg = ActionPolicy.evaluate_risk(action_type="TYPE", value="change password to 1234")
    assert risk == RiskLevel.DANGEROUS
    assert "change password" in msg.lower()

    # Dangerous terminal pattern
    risk, msg = ActionPolicy.evaluate_risk(action_type="RUN_TERMINAL", value="rm -rf /")
    assert risk == RiskLevel.DANGEROUS


def test_task_verifier_evaluation():
    ctx = UIContext(
        active_application="Google Chrome",
        window_title="Flutter Tutorial - YouTube",
        url="https://www.youtube.com/watch?v=flutter101",
        observed_elements=[
            UIElement(id="player", role="video", name="Flutter Tutorial Player")
        ]
    )

    # Video playback goal verification
    verified, reason = TaskVerifier.verify_goal("video is playing", ctx)
    assert verified is True

    # Search results goal verification
    ctx.observed_elements.extend([
        UIElement(id="res1", role="link", name="Flutter Tutorial #1"),
        UIElement(id="res2", role="link", name="Flutter Tutorial #2")
    ])
    verified, reason = TaskVerifier.verify_goal("search results visible", ctx)
    assert verified is True


def test_universal_ui_agent_task_execution_and_cancellation():
    agent = UniversalUIAgent()

    # Immediate cancellation command
    res = agent.run_task("ALONE, stop")
    assert res["success"] is True
    assert res["cancelled"] is True

    # Progress tracking callback test
    progress_states = []
    def on_progress(p: TaskProgress):
        progress_states.append(p.state)

    res2 = agent.run_task("scroll down", on_progress=on_progress)
    assert res2["success"] is True
    assert len(progress_states) > 0
    assert TaskState.WORKING in progress_states or TaskState.COMPLETE in progress_states


def test_no_hardcoded_application_commands():
    """Ensure no hardcoded application-specific functions exist in UniversalUIAgent or ActionPlanner."""
    planner = ActionPlanner()
    assert not hasattr(planner, "youtube_search")
    assert not hasattr(planner, "youtube_play")
    assert not hasattr(planner, "chrome_search")
    assert not hasattr(planner, "gmail_send")
    assert not hasattr(planner, "appstore_search")

    agent = UniversalUIAgent()
    assert not hasattr(agent, "youtube_search")
    assert not hasattr(agent, "youtube_play")
    assert not hasattr(agent, "chrome_search")
    assert not hasattr(agent, "gmail_send")
    assert not hasattr(agent, "appstore_search")
