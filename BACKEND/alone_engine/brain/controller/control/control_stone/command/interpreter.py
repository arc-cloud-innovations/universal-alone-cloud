"""
CONTROL STONE 1.0 — Natural Language Android Command Interpreter.
Converts conversational device instructions into structured actions and parameters.
Strictly Android execution only. Never engages in general chat or web research.
"""

import re
from typing import Dict, Any, List, Optional
from brain.schemas.control.models import (
    StoneActionRequest, AndroidActionStep, ActionType, RiskLevel
)


class CommandInterpreter:
    """Parses natural language Android instructions into structured action sequences."""

    APP_PACKAGES = {
        "youtube": "com.google.android.youtube",
        "chrome": "com.android.chrome",
        "browser": "com.android.chrome",
        "settings": "com.android.settings",
        "camera": "com.android.camera2",
        "messages": "com.google.android.apps.messaging",
        "sms": "com.google.android.apps.messaging",
        "phone": "com.google.android.dialer",
        "files": "com.google.android.documentsui",
        "whatsapp": "com.whatsapp",
        "maps": "com.google.android.apps.maps",
    }

    def interpret(self, command: str, request_id: Optional[str] = None) -> StoneActionRequest:
        import uuid
        req_id = request_id or str(uuid.uuid4())
        lower = command.strip().lower()

        target_app = None
        for app_name, pkg in self.APP_PACKAGES.items():
            if app_name in lower:
                target_app = app_name
                break

        steps: List[AndroidActionStep] = []
        risk_level = RiskLevel.LOW_RISK
        confirmation_required = False

        # 1. Navigation / Global actions
        if lower in ["go back", "back"]:
            steps.append(AndroidActionStep(action=ActionType.BACK, expected_state="previous_screen"))
        elif lower in ["go home", "home", "open home"]:
            steps.append(AndroidActionStep(action=ActionType.HOME, expected_state="home_launcher"))
        elif "scroll down" in lower:
            steps.append(AndroidActionStep(action=ActionType.SCROLL, parameters={"direction": "down"}))
        elif "scroll up" in lower:
            steps.append(AndroidActionStep(action=ActionType.SCROLL, parameters={"direction": "up"}))

        # 2. System Settings (Wi-Fi, Bluetooth, Battery)
        elif "wi-fi" in lower or "wifi" in lower:
            state = "on" if "on" in lower else ("off" if "off" in lower else "toggle")
            risk_level = RiskLevel.MEDIUM_RISK
            steps.append(
                AndroidActionStep(
                    action=ActionType.CHANGE_SETTING,
                    target="wifi",
                    parameters={"state": state},
                    risk_level=risk_level,
                    expected_state=f"wifi_{state}"
                )
            )
        elif "battery" in lower:
            steps.append(
                AndroidActionStep(
                    action=ActionType.READ_DEVICE_INFO,
                    target="battery",
                    expected_state="battery_telemetry"
                )
            )

        # 3. High-Risk Actions (Delete, Send money, wipe)
        elif "delete" in lower or "remove file" in lower:
            risk_level = RiskLevel.HIGH_RISK
            confirmation_required = True
            steps.append(
                AndroidActionStep(
                    action=ActionType.FILE_OPERATION,
                    parameters={"operation": "delete"},
                    risk_level=RiskLevel.HIGH_RISK,
                    expected_state="file_deleted"
                )
            )

        # 4. App Automation & Multi-Step (e.g. "Open YouTube and search for Telugu movies")
        elif target_app:
            steps.append(
                AndroidActionStep(
                    action=ActionType.LAUNCH_APP,
                    target=self.APP_PACKAGES[target_app],
                    parameters={"app_name": target_app},
                    expected_state=f"{target_app}_launched"
                )
            )

            # Check for embedded search query
            search_match = re.search(r"search (?:for )?(.+)", lower)
            if search_match:
                search_query = search_match.group(1).strip()
                steps.append(AndroidActionStep(action=ActionType.FIND_ELEMENT, target="search_button"))
                steps.append(AndroidActionStep(action=ActionType.TAP, target="search_button"))
                steps.append(
                    AndroidActionStep(
                        action=ActionType.TYPE_TEXT,
                        parameters={"text": search_query},
                        expected_state=f"query_entered_{search_query}"
                    )
                )
                steps.append(AndroidActionStep(action=ActionType.SUBMIT, expected_state="search_results_visible"))
        else:
            # Fallback launch or inspection
            steps.append(
                AndroidActionStep(
                    action=ActionType.OBSERVE_SCREEN,
                    parameters={"query": command}
                )
            )

        return StoneActionRequest(
            request_id=req_id,
            source="CONTROL_STONE_1_0",
            objective=command,
            target_app=target_app,
            actions=steps,
            risk_level=risk_level,
            confirmation_required=confirmation_required,
            expected_result=f"Completed {command}"
        )
