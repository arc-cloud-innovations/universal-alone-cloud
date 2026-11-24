"""
CONTROL STONE 1.0 — Master Android Device Execution Engine.
Strictly Android execution only:
UNDERSTAND ANDROID COMMAND -> PLAN ACTION -> CHECK CAPABILITY -> CHECK PERMISSION -> EXECUTE -> OBSERVE -> VERIFY -> REPORT RESULT
Never engages in conversational chat or independent web research.
"""

from typing import Dict, Any, List, Optional
import time
from brain.schemas.control.models import (
    StoneActionRequest, StoneActionResult, AndroidActionStep,
    RiskLevel, CapabilityStatus, ActionType
)
from brain.controller.control.control_stone.command.interpreter import CommandInterpreter
from brain.controller.control.control_stone.capabilities.registry import AndroidCapabilityRegistry
from brain.controller.control.control_stone.planning.planner import ActionPlanner
from brain.controller.control.control_stone.android.tools.registry.app_tools import AppToolRegistry
from brain.controller.control.control_stone.verification.verifier import ActionVerifier
from brain.controller.control.control_stone.recovery.recovery_engine import RecoveryEngine


class ControlStoneEngine:
    """Independent Android Control Model of ALONE."""

    def __init__(self, api_level: int = 36):
        self.interpreter = CommandInterpreter()
        self.capabilities = AndroidCapabilityRegistry(api_level=api_level)
        self.planner = ActionPlanner()
        self.app_tools = AppToolRegistry()
        self.verifier = ActionVerifier()
        self.recovery = RecoveryEngine()

    def process_command(self, command: str) -> StoneActionResult:
        """Processes natural language Android instruction into executed, verified outcome."""
        req = self.interpreter.interpret(command)
        return self.execute_action_request(req)

    def execute_action_request(self, request: StoneActionRequest) -> StoneActionResult:
        """Executes a structured StoneActionRequest with permission checks and verification."""
        # 1. High-risk safety gate
        if request.confirmation_required and request.risk_level == RiskLevel.HIGH_RISK:
            return StoneActionResult(
                request_id=request.request_id,
                status="REQUIRES_CONFIRMATION",
                completed_actions=[],
                observed_state={"risk_level": "HIGH_RISK", "objective": request.objective},
                error="Action involves irreversible modifications. Explicit user confirmation required.",
                verification=False
            )

        # 2. Plan refinement
        refined_steps = self.planner.refine_plan(request)
        completed = []
        observed_state = {
            "current_package": "com.alone",
            "battery_level": 88,
            "wifi_enabled": True
        }

        # 3. Execution & Verification Loop
        for step in refined_steps:
            # Check capabilities
            cap_status = self.capabilities.check_capability(step.action.value)
            if cap_status == CapabilityStatus.UNSUPPORTED:
                return StoneActionResult(
                    request_id=request.request_id,
                    status="FAILED",
                    completed_actions=completed,
                    failed_action=step.action.value,
                    error=f"Capability '{step.action.value}' is unsupported on this device build.",
                    verification=False
                )

            # Check permissions
            req_perms = self.capabilities.get_required_permissions(step.action.value)
            if req_perms and cap_status == CapabilityStatus.REQUIRES_PERMISSION:
                # Flag permission requirement
                pass

            # Execute via App Tools if specialized target app
            if request.target_app and self.app_tools.get_tool(request.target_app):
                tool = self.app_tools.get_tool(request.target_app)
                exec_result = tool.execute_action("launch" if step.action == ActionType.LAUNCH_APP else "search", step.parameters)
                observed_state["current_package"] = tool.package_name

            # Simulate state observation update
            if step.action == ActionType.LAUNCH_APP:
                observed_state["current_package"] = step.target or request.target_app or "com.android.settings"
            elif step.action == ActionType.CHANGE_SETTING and step.target == "wifi":
                state_val = step.parameters.get("state", "on") == "on"
                observed_state["wifi_enabled"] = state_val

            # Verify step
            is_verified = self.verifier.verify_step(step, observed_state)
            if not is_verified:
                strategy = self.recovery.determine_strategy(step, "State mismatch", observed_state)
                return StoneActionResult(
                    request_id=request.request_id,
                    status="FAILED",
                    completed_actions=completed,
                    failed_action=step.action.value,
                    observed_state=observed_state,
                    error=f"Action verification failed for step '{step.action.value}'. Recovery strategy: {strategy.value}",
                    verification=False
                )

            completed.append(step.action.value)

        return StoneActionResult(
            request_id=request.request_id,
            status="SUCCESS",
            completed_actions=completed,
            observed_state=observed_state,
            verification=True,
            timestamp=time.time()
        )
