"""
Comprehensive Automated Tests for CONTROL STONE 1.0.
Verifies:
- Android command interpretation
- Multi-step action decomposition
- Risk level classification (LOW, MEDIUM, HIGH)
- High-risk user confirmation gate
- AndroidCapabilityRegistry enforcement
- AppToolRegistry structured execution
- Expected state vs actual state verification
- Failure recovery strategies (RETRY, REPLAN, ASK_USER, ABORT)
"""

import pytest
from brain.schemas.control.models import RiskLevel, ActionType, CapabilityStatus, RecoveryStrategy
from brain.controller.control.control_stone.command.interpreter import CommandInterpreter
from brain.controller.control.control_stone.capabilities.registry import AndroidCapabilityRegistry
from brain.controller.control.control_stone.android.tools.registry.app_tools import AppToolRegistry
from brain.controller.control.control_stone.verification.verifier import ActionVerifier
from brain.controller.control.control_stone.recovery.recovery_engine import RecoveryEngine
from brain.controller.control.control_stone.control_engine import ControlStoneEngine


def test_command_interpreter_multi_step_youtube():
    interpreter = CommandInterpreter()
    req = interpreter.interpret("Open YouTube and search for Telugu movies")

    assert req.target_app == "youtube"
    assert len(req.actions) >= 4
    action_types = [a.action for a in req.actions]
    assert ActionType.LAUNCH_APP in action_types
    assert ActionType.TYPE_TEXT in action_types
    assert req.risk_level == RiskLevel.LOW_RISK


def test_command_interpreter_settings_and_risk():
    interpreter = CommandInterpreter()

    # Wi-Fi toggle
    req_wifi = interpreter.interpret("Turn on Wi-Fi")
    assert req_wifi.actions[0].action == ActionType.CHANGE_SETTING
    assert req_wifi.risk_level == RiskLevel.MEDIUM_RISK

    # Battery
    req_batt = interpreter.interpret("Show my battery level")
    assert req_batt.actions[0].action == ActionType.READ_DEVICE_INFO

    # High-risk delete command
    req_delete = interpreter.interpret("Delete this file")
    assert req_delete.risk_level == RiskLevel.HIGH_RISK
    assert req_delete.confirmation_required is True


def test_high_risk_confirmation_gate():
    engine = ControlStoneEngine()
    # Attempting to delete a file without confirmation must be blocked
    result = engine.process_command("Delete this file")
    assert result.status == "REQUIRES_CONFIRMATION"
    assert result.verification is False


def test_capability_registry():
    registry = AndroidCapabilityRegistry(api_level=36)
    assert registry.check_capability("launch_app") == CapabilityStatus.SUPPORTED
    assert registry.check_capability("app_functions") == CapabilityStatus.SUPPORTED
    assert registry.check_capability("settings_access") == CapabilityStatus.REQUIRES_PERMISSION

    older_registry = AndroidCapabilityRegistry(api_level=33)
    assert older_registry.check_capability("app_functions") == CapabilityStatus.UNSUPPORTED


def test_app_tool_registry():
    registry = AppToolRegistry()
    yt = registry.get_tool("youtube")
    assert yt is not None
    res = yt.execute_action("search", {"query": "Telugu movies"})
    assert res["status"] == "SUCCESS"
    assert "Telugu movies" in res["intent"]


def test_action_verifier_expected_vs_actual():
    verifier = ActionVerifier()
    interpreter = CommandInterpreter()
    req = interpreter.interpret("Open YouTube")
    step = req.actions[0]

    # Matching state
    assert verifier.verify_step(step, {"current_package": "com.google.android.youtube"}) is True


def test_recovery_engine():
    recovery = RecoveryEngine()
    interpreter = CommandInterpreter()
    req = interpreter.interpret("Open Chrome")
    step = req.actions[0]

    strat1 = recovery.determine_strategy(step, "Permission denied for operation", {})
    assert strat1 == RecoveryStrategy.REQUEST_PERMISSION

    strat2 = recovery.determine_strategy(step, "Element not found on screen", {})
    assert strat2 == RecoveryStrategy.REPLAN


def test_control_stone_end_to_end_execution():
    engine = ControlStoneEngine()
    result = engine.process_command("Open YouTube")
    assert result.status == "SUCCESS"
    assert result.verification is True
    assert "com.google.android.youtube" in result.observed_state["current_package"]
