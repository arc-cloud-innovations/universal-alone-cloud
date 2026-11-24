import pytest
from app.ai.intent import RuleBasedIntentDetector
from app.agents.macos.browser import MacOSBrowserController
from app.verification.recovery import RecoveryManager
from app.ai.brain import get_ai_provider


def test_intent_detection_browser_search():
    res = RuleBasedIntentDetector.detect("open chrome search for the new telugu movies")
    assert res is not None
    assert res.intent == "browser_search"
    assert res.parameters["query"] == "the new telugu movies"
    assert "chrome" in res.parameters["browser"].lower()


def test_intent_detection_search_on_chrome():
    res = RuleBasedIntentDetector.detect("search on chrome for python tutorials")
    assert res is not None
    assert res.intent == "browser_search"
    assert res.parameters["query"] == "python tutorials"


def test_recovery_manager_active_self_healing():
    class MockAgent:
        def execute_tool(self, tool_name, params):
            return {"success": True, "browser": "Google Chrome"}

    agent = MockAgent()
    # If open_app was called with a search-like phrase, RecoveryManager self-heals by running browser_search
    reply = RecoveryManager.handle_failure(
        tool_name="open_app",
        params={"app_name": "chrome search for the new telugu movies"},
        reason="Application not found",
        user_command="open chrome search for the new telugu movies",
        agent=agent
    )
    assert "searched for" in reply or "Google Chrome" in reply


def test_recovery_manager_mistral_diagnosis():
    ai = get_ai_provider("mistral")
    reply = RecoveryManager.handle_failure(
        tool_name="open_app",
        params={"app_name": "unknown_test_tool_xyz"},
        reason="Could not open unknown_test_tool_xyz: not found",
        user_command="open unknown_test_tool_xyz",
        ai_provider=ai
    )
    assert len(reply) > 20
    assert "unknown_test_tool_xyz" in reply.lower() or "installed" in reply.lower() or "sorry" in reply.lower()
