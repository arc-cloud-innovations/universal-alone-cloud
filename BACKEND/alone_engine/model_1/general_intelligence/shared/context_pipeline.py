"""ALONE Model 1 — Shared Context Pipeline.
Prepares dialogue history and context windows into structured prompts for the shared foundation model.
"""

from typing import List, Optional, Dict
from model_1.general_intelligence.data.conversation_schemas import ConversationTurn


class ContextPipeline:
    """Prepares model prompts incorporating system guidelines and conversation context."""

    BASE_SYSTEM_PROMPT = (
        "You are ALONE Model 1, an intelligent General Intelligence AI assistant. "
        "Provide accurate, clear, logically sound, and helpful answers. "
        "Distinguish known facts from uncertainty and maintain conversational consistency."
    )

    @classmethod
    def build_prompt(
        cls,
        user_message: str,
        history: Optional[List[ConversationTurn]] = None,
        system_prompt: Optional[str] = None,
        max_turns: int = 6
    ) -> str:
        """Constructs a context-aware prompt from history and current message."""
        sys_text = system_prompt or cls.BASE_SYSTEM_PROMPT
        parts = [f"<|im_start|>system\n{sys_text}<|im_end|>"]

        if history:
            recent_turns = history[-max_turns:]
            for turn in recent_turns:
                parts.append(f"<|im_start|>user\n{turn.user_message}<|im_end|>")
                parts.append(f"<|im_start|>assistant\n{turn.assistant_response}<|im_end|>")

        parts.append(f"<|im_start|>user\n{user_message}<|im_end|>")
        parts.append("<|im_start|>assistant\n")

        return "\n".join(parts)

    @classmethod
    def build_messages(
        cls,
        user_message: str,
        history: Optional[List[ConversationTurn]] = None,
        system_prompt: Optional[str] = None,
        max_turns: int = 6
    ) -> List[Dict[str, str]]:
        """Constructs a structured chat messages array for foundation LLM inference."""
        sys_text = system_prompt or cls.BASE_SYSTEM_PROMPT
        messages: List[Dict[str, str]] = [{"role": "system", "content": sys_text}]

        if history:
            recent_turns = history[-max_turns:]
            for turn in recent_turns:
                messages.append({"role": "user", "content": turn.user_message})
                messages.append({"role": "assistant", "content": turn.assistant_response})

        messages.append({"role": "user", "content": user_message})
        return messages

