import pytest
from app.ai.intent import RuleBasedIntentDetector
from app.core.state import StateMachine, AssistantState
from app.tools.ui_control_tool import DynamicUIControlTool
from app.agents.base_agent import BaseAgent


def test_screen_command_intents():
    # 1. Search commands
    res1 = RuleBasedIntentDetector.detect("search Telugu movies")
    assert res1 is not None
    assert res1.tool_name == "dynamic_ui_control"
    assert "telugu movies" in res1.parameters.get("query", "").lower() or "telugu movies" in res1.parameters.get("command", "").lower()

    res2 = RuleBasedIntentDetector.detect("can you search Telugu movies")
    assert res2 is not None
    assert res2.tool_name == "dynamic_ui_control"

    # 2. Click option
    res3 = RuleBasedIntentDetector.detect("click first option")
    assert res3 is not None
    assert res3.tool_name == "screen_click"
    assert res3.parameters.get("target") == "first_video"

    # 3. Media control
    res4 = RuleBasedIntentDetector.detect("play")
    assert res4 is not None
    assert res4.tool_name == "media_control"
    assert res4.parameters.get("action") == "play"

    res5 = RuleBasedIntentDetector.detect("pause")
    assert res5 is not None
    assert res5.tool_name == "media_control"
    assert res5.parameters.get("action") == "pause"

    # 4. Scroll
    res6 = RuleBasedIntentDetector.detect("scroll down")
    assert res6 is not None
    assert res6.tool_name == "screen_scroll"
    assert res6.parameters.get("direction") == "down"

    # 5. App Store / Window search
    res7 = RuleBasedIntentDetector.detect("search in App Store for Telegram")
    assert res7 is not None
    assert res7.tool_name == "active_window_task"
    assert res7.parameters.get("action") == "search"
    assert "app store" in res7.parameters.get("app_name", "").lower()


def test_state_machine_resilience():
    sm = StateMachine(initial_state=AssistantState.IDLE)
    sm.transition_to(AssistantState.LISTENING)
    assert sm.current_state == AssistantState.LISTENING

    # LISTENING -> RESPONDING (which previously raised ValueError)
    sm.transition_to(AssistantState.RESPONDING)
    assert sm.current_state == AssistantState.RESPONDING

    # RESPONDING -> IDLE
    sm.transition_to(AssistantState.IDLE)
    assert sm.current_state == AssistantState.IDLE

    # IDLE -> LISTENING -> THINKING -> IDLE
    sm.transition_to(AssistantState.LISTENING)
    sm.transition_to(AssistantState.THINKING)
    sm.transition_to(AssistantState.IDLE)
    assert sm.current_state == AssistantState.IDLE


def test_dynamic_ui_control_tool_execution():
    tool = DynamicUIControlTool()
    # Pass query parameter
    res = tool.execute(None, query="search Telugu movies")
    assert "success" in res


def test_screen_learner_and_learning_intents():
    from app.ui_control.context import UIContext
    from app.ui_control.screen_learner import ScreenLearner
    from app.ui_control.planner import DynamicUIPlanner
    from app.ui_control.action_primitives import UIElement, UIActionType

    # 1. Test intent detection for screen learning
    res_learn1 = RuleBasedIntentDetector.detect("learn how to control this screen")
    assert res_learn1 is not None
    assert res_learn1.tool_name == "dynamic_ui_control"

    res_learn2 = RuleBasedIntentDetector.detect("create commands for this window")
    assert res_learn2 is not None
    assert res_learn2.tool_name == "dynamic_ui_control"

    # 2. Test ScreenLearner on an active context
    ctx = UIContext(
        active_application="App Store",
        window_title="App Store - Discover",
        is_browser=False,
        observed_elements=[
            UIElement(id="search_btn", name="Search", role="searchfield"),
            UIElement(id="discover_tab", name="Discover", role="tab"),
            UIElement(id="arcade_tab", name="Arcade", role="tab")
        ]
    )

    learned = ScreenLearner.learn_screen_features(ctx)
    assert learned["success"] is True
    assert "App Store" in learned["app_name"]
    assert len(learned["features"]) > 0
    assert len(learned["learned_commands"]) > 0

    # 3. Test DynamicUIPlanner planning for learning
    actions = DynamicUIPlanner.plan("learn how to control this screen", ctx)
    assert len(actions) >= 2
    assert actions[0].action_type == UIActionType.OBSERVE
    assert actions[1].action_type == UIActionType.VERIFY

