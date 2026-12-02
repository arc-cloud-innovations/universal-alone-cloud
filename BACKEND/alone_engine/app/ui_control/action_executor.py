"""
ALONE Dynamic UI Control Engine - Action Executor
Safely executes atomic primitive actions against macOS and Browser targets.
"""

import time
import subprocess
from typing import Dict, Any, Optional
from app.ui_control.action_primitives import (
    UIActionType, PrimitiveAction, ActionResult, UIElement
)
from app.ui_control.context import UIContext
from app.ui_control.observer import UIObserver
from app.ui_control.element_finder import ElementFinder
from app.ui_control.recovery import UIRecoveryManager
from app.ui_control.verifier import UIVerifier
from app.ui_control.macos.agent import MacOSUIAgent
from app.ui_control.browser.browser_agent import BrowserAgent
from app.utils.logger import get_logger

logger = get_logger("ui_control.action_executor")


class ActionExecutor:
    """Executes single primitive actions within the Observe -> Act -> Observe -> Verify loop."""

    # High-risk action verification guard
    HIGH_RISK_KEYWORDS = ["delete", "format", "wipe", "rm -rf", "kill -9", "shutdown", "purchase", "pay"]

    @classmethod
    def execute_primitive(cls, action: PrimitiveAction, context: UIContext) -> ActionResult:
        """Executes a single primitive action safely with pre/post observation and verification."""
        action_type = action.action_type
        target = action.target or ""
        value = action.value or ""

        logger.info(f"Executing Primitive: {action_type.value} target='{target}' value='{value}'")

        # Security check: high-risk keyword guard
        combined_text = f"{target} {value}".lower()
        if any(w in combined_text for w in cls.HIGH_RISK_KEYWORDS):
            return ActionResult(
                success=False,
                action_type=action_type,
                message=f"Action '{target}' is flagged as high-risk and requires explicit user confirmation.",
                error="HIGH_RISK_CONFIRMATION_REQUIRED"
            )

        pre_context = context.model_copy(deep=True)
        exec_ok = False

        # 1. OBSERVE
        if action_type == UIActionType.OBSERVE:
            UIObserver.observe(context)
            return ActionResult(
                success=True,
                action_type=action_type,
                message=f"Observed {context.active_application}: {len(context.observed_elements)} elements discovered.",
                observed_state={"app": context.active_application, "elements": len(context.observed_elements)}
            )

        # 2. OPEN_APPLICATION
        elif action_type == UIActionType.OPEN_APPLICATION:
            app_to_open = target or value
            script = f'tell application "{app_to_open}" to activate'
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=5)
            exec_ok = (res.returncode == 0)
            context.active_application = app_to_open
            context.is_browser = any(b in app_to_open.lower() for b in UIObserver.BROWSER_PROCESSES)

        # 2b. CLOSE_APPLICATION
        elif action_type == UIActionType.CLOSE_APPLICATION:
            app_to_close = target or value or context.active_application
            script = f'tell application "{app_to_close}" to quit'
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=5)
            exec_ok = (res.returncode == 0)

        # 2c. SWITCH_APPLICATION / FOCUS_WINDOW
        elif action_type in [UIActionType.SWITCH_APPLICATION, UIActionType.FOCUS_WINDOW]:
            app_to_switch = target or value
            if app_to_switch:
                script = f'tell application "{app_to_switch}" to activate'
                res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=5)
                exec_ok = (res.returncode == 0)
                context.active_application = app_to_switch
                context.is_browser = any(b in app_to_switch.lower() for b in UIObserver.BROWSER_PROCESSES)
            else:
                exec_ok = True

        # 3. OPEN_URL
        elif action_type == UIActionType.OPEN_URL:
            url_to_open = target or value
            browser_name = context.active_application if context.is_browser else "Google Chrome"
            context.active_application = browser_name
            context.is_browser = True
            context.url = url_to_open
            exec_ok = BrowserAgent.open_url(url_to_open, browser_name)

        # 4. FIND
        elif action_type == UIActionType.FIND:
            elem = ElementFinder.find(target, context)
            if not elem:
                elem = UIRecoveryManager.recover_element_search(target, context)
            if elem:
                return ActionResult(
                    success=True,
                    action_type=action_type,
                    message=f"Found element '{elem.name or elem.role}' for target '{target}'.",
                    observed_element=elem
                )
            return ActionResult(
                success=False,
                action_type=action_type,
                message=f"Element matching '{target}' could not be located.",
                error="ELEMENT_NOT_FOUND"
            )

        # 5. FOCUS
        elif action_type == UIActionType.FOCUS:
            elem = ElementFinder.find(target, context) if target else None
            if not elem and target:
                elem = UIRecoveryManager.recover_element_search(target, context)
            if context.is_browser and elem:
                exec_ok = BrowserAgent.focus_element(elem, context.active_application)
            elif elem:
                exec_ok = MacOSUIAgent.focus_element(elem, context.active_application)
            else:
                exec_ok = True  # Target already assumed focused

        # 6. TYPE
        elif action_type == UIActionType.TYPE:
            text_to_type = value or target
            elem = ElementFinder.find(target, context) if target and value else None
            if context.is_browser:
                exec_ok = BrowserAgent.type_text(text_to_type, elem, context.active_application)
            else:
                exec_ok = MacOSUIAgent.type_into_element(text_to_type, elem, context.active_application)

        # 7. KEYPRESS
        elif action_type == UIActionType.KEYPRESS:
            key = (value or target or "enter").lower()
            modifiers = action.parameters.get("modifiers")
            exec_ok = MacOSUIAgent.press_key(key, modifiers=modifiers, app_name=context.active_application)

        # 8. CLICK
        elif action_type == UIActionType.CLICK:
            elem = ElementFinder.find(target, context) if target else None
            if not elem and target:
                elem = UIRecoveryManager.recover_element_search(target, context)
            if context.is_browser and elem:
                exec_ok = BrowserAgent.click_element(elem, context.active_application)
            elif elem:
                exec_ok = MacOSUIAgent.click_element(elem, context.active_application)
            else:
                # Direct click via active app Enter/Space or general click
                exec_ok = MacOSUIAgent.press_key("space", app_name=context.active_application)

        # 8b. DOUBLE_CLICK
        elif action_type == UIActionType.DOUBLE_CLICK:
            elem = ElementFinder.find(target, context) if target else None
            if elem and elem.bounds and elem.bounds.width > 0:
                from app.ui_control.macos.mouse import MacOSMouse
                cx = elem.bounds.center_x
                cy = elem.bounds.center_y
                exec_ok = MacOSMouse.click(cx, cy)
                time.sleep(0.05)
                exec_ok = MacOSMouse.click(cx, cy)
            else:
                exec_ok = MacOSUIAgent.press_key("enter", app_name=context.active_application)

        # 8c. RIGHT_CLICK
        elif action_type == UIActionType.RIGHT_CLICK:
            elem = ElementFinder.find(target, context) if target else None
            if elem and elem.bounds and elem.bounds.width > 0:
                from app.ui_control.macos.mouse import MacOSMouse
                exec_ok = MacOSMouse.right_click(elem.bounds.center_x, elem.bounds.center_y)
            else:
                exec_ok = True

        # 8d. OPEN
        elif action_type == UIActionType.OPEN:
            target_str = target or value
            if target_str.startswith("http://") or target_str.startswith("https://") or "www." in target_str:
                browser_name = context.active_application if context.is_browser else "Google Chrome"
                context.active_application = browser_name
                context.is_browser = True
                context.url = target_str
                exec_ok = BrowserAgent.open_url(target_str, browser_name)
            else:
                elem = ElementFinder.find(target, context) if target else None
                if elem:
                    exec_ok = BrowserAgent.click_element(elem, context.active_application) if context.is_browser else MacOSUIAgent.click_element(elem, context.active_application)
                else:
                    script = f'tell application "{target_str}" to activate'
                    res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=5)
                    exec_ok = (res.returncode == 0)
                    context.active_application = target_str

        # 9. SCROLL
        elif action_type == UIActionType.SCROLL:
            direction = (value or target or "down").lower()
            if context.is_browser:
                exec_ok = BrowserAgent.scroll(direction, context.active_application)
            else:
                exec_ok = MacOSUIAgent.scroll(direction, context.active_application)

        # 10. WAIT
        elif action_type == UIActionType.WAIT:
            seconds = float(action.parameters.get("seconds", 1.0))
            time.sleep(min(seconds, 5.0))
            exec_ok = True

        # 11. BACK / FORWARD / REFRESH
        elif action_type in [UIActionType.BACK, UIActionType.FORWARD]:
            act = "back" if action_type == UIActionType.BACK else "forward"
            if context.is_browser:
                exec_ok = BrowserAgent.navigate(act, context.active_application)
            else:
                from app.ui_control.macos.keyboard import MacOSKeyboard
                exec_ok = MacOSKeyboard.press_key("[" if action_type == UIActionType.BACK else "]", modifiers=["command"])

        elif action_type == UIActionType.REFRESH:
            if context.is_browser:
                exec_ok = BrowserAgent.navigate("refresh", context.active_application)
            else:
                from app.ui_control.macos.keyboard import MacOSKeyboard
                exec_ok = MacOSKeyboard.press_key("r", modifiers=["command"])

        # 12. SELECT
        elif action_type == UIActionType.SELECT:
            elem = ElementFinder.find(target, context) if target else None
            if elem:
                exec_ok = BrowserAgent.click_element(elem, context.active_application) if context.is_browser else MacOSUIAgent.click_element(elem, context.active_application)
            else:
                exec_ok = MacOSUIAgent.press_key("enter", app_name=context.active_application)

        # 13. HOVER
        elif action_type == UIActionType.HOVER:
            from app.ui_control.macos.mouse import MacOSMouse
            elem = ElementFinder.find(target, context) if target else None
            if elem and elem.bounds.width > 0:
                center_x = elem.bounds.x + elem.bounds.width / 2
                center_y = elem.bounds.y + elem.bounds.height / 2
                exec_ok = MacOSMouse.move(center_x, center_y)
            else:
                exec_ok = True

        # 14. VERIFY
        elif action_type == UIActionType.VERIFY:
            UIObserver.observe(context)
            exec_ok = True

        # Post-action observation & verification
        post_context = context
        res = UIVerifier.verify_action(
            action_type=action_type,
            expected_target=target or value,
            pre_context=pre_context,
            post_context=post_context,
            execution_result=exec_ok
        )
        if action.parameters.get("guide"):
            res.message = action.parameters["guide"]
        elif action.parameters.get("message"):
            res.message = action.parameters["message"]
        context.record_action_result(res)
        return res
