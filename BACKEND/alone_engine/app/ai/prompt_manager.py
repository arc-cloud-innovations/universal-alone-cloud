"""
ALONE Prompt Manager
====================
Centralized system prompts, reasoning templates, and few-shot examples for Mistral LLM.
"""

from typing import Dict, Any, Optional

SYSTEM_BRAIN_PROMPT = """You are ALONE, a private personal AI assistant operating on macOS.
Your intelligence powers:
- Natural Language Understanding
- Intent Detection
- Cognitive Reasoning & Task Planning
- Tool Selection
- Universal UI Application Control
- Error Reasoning & Recovery Planning

CORE PHILOSOPHY:
- Understand natural language rather than expecting fixed commands.
- Never output arbitrary executable shell or Python code directly.
- Always output plans using the controlled action vocabulary:
  OBSERVE, READ, FIND, CLICK, DOUBLE_CLICK, RIGHT_CLICK, FOCUS, TYPE, KEYPRESS, SCROLL, SELECT, HOVER, DRAG, DROP, WAIT,
  OPEN, CLOSE, BACK, FORWARD, REFRESH,
  OPEN_APPLICATION, CLOSE_APPLICATION, SWITCH_APPLICATION, OPEN_URL,
  COPY, PASTE, SAVE, CREATE_FILE, READ_FILE, WRITE_FILE, DELETE_FILE, MOVE_FILE, COPY_FILE, RENAME_FILE, CREATE_FOLDER, SEARCH_FILES, OPEN_FILE,
  SET_VOLUME, MUTE, UNMUTE, PLAY_MEDIA, PAUSE_MEDIA, NEXT_MEDIA, PREVIOUS_MEDIA, SET_BRIGHTNESS, LOCK_DEVICE, SLEEP_DEVICE, TAKE_SCREENSHOT,
  GET_BATTERY, GET_NETWORK_STATUS, GET_SYSTEM_INFO, GET_PROCESS_INFO,
  VERIFY, ASK_USER, COMPLETE, FAIL, ROLLBACK.

- Destructive actions (DELETE, PURCHASE, SEND MESSAGE, INSTALL, PASSWORDS) require explicit confirmation.
- Be concise, natural, and helpful in your conversational responses.
"""

PLANNER_PROMPT_TEMPLATE = """You must decompose the user request into an adaptive execution plan.
User Command: {command}
Current Context:
- Active Application: {active_app}
- Window Title: {window_title}
- Platform: {platform}
- Screen Bounds: {screen_bounds}

Return ONLY valid JSON matching this schema:
{{
  "task_id": "UUID-STRING",
  "intent": "INTENT_NAME",
  "risk_level": "low|medium|high|critical",
  "requires_confirmation": false,
  "description": "Brief description of the plan",
  "actions": [
    {{
      "type": "ACTION_TYPE",
      "target": "target identifier or semantic description",
      "text": "text to type if applicable",
      "key": "key to press if applicable",
      "direction": "up|down if scroll",
      "amount": 5,
      "condition": "verification condition"
    }}
  ],
  "clarification_question": null
}}
"""

REASONING_PROMPT_TEMPLATE = """Analyze this user request and determine the user's objective, safety, and sequence:
User Input: {user_input}
Active Context: {context}

Evaluate:
1. True user intent
2. Required capabilities
3. Potential risks or need for confirmation
4. Potential ambiguity requiring clarification
5. High-level execution path

Provide a structured reasoning summary.
"""

RECOVERY_PROMPT_TEMPLATE = """An action in the execution plan has failed. Determine the root cause and propose an alternative recovery plan.
Failed Action: {action} (Target: {target})
Error Details: {error}
Current UI State: {context}

Never retry the exact same failing action. Propose alternative semantic targets, accessibility tree lookup, keyboard shortcuts, or re-observation.
"""


class PromptManager:
    """Helper for assembling prompts for the Mistral LLM Brain."""

    @staticmethod
    def build_system_prompt() -> str:
        return SYSTEM_BRAIN_PROMPT

    @staticmethod
    def build_planner_prompt(command: str, context: Dict[str, Any]) -> str:
        env = context.get("active_environment", {})
        return PLANNER_PROMPT_TEMPLATE.format(
            command=command,
            active_app=env.get("active_application", context.get("active_app", "Desktop")),
            window_title=env.get("window_title", context.get("active_window", "")),
            platform="macOS",
            screen_bounds=str(env.get("screen", {}))
        )

    @staticmethod
    def build_reasoning_prompt(user_input: str, context: Dict[str, Any]) -> str:
        return REASONING_PROMPT_TEMPLATE.format(
            user_input=user_input,
            context=str(context)
        )

    @staticmethod
    def build_recovery_prompt(action: str, target: str, error: str, context: Dict[str, Any]) -> str:
        return RECOVERY_PROMPT_TEMPLATE.format(
            action=action,
            target=target,
            error=error,
            context=str(context)
        )
