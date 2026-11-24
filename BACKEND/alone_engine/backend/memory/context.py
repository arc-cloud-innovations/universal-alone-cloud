"""
ALONE Context Window Management Engine
======================================
Manages prompt context budgets by dynamically assembling recent messages,
rolling conversation summaries, and relevant memories without overflowing limits.
"""

from typing import List, Dict, Any, Optional

MAX_DEFAULT_CONTEXT_TOKENS = 4096
RESERVED_COMPLETION_TOKENS = 800
APPROX_CHARS_PER_TOKEN = 4


class ContextEngine:
    """Assembles and compacts context for model prompts."""

    def __init__(self, max_context_tokens: int = MAX_DEFAULT_CONTEXT_TOKENS):
        self.max_tokens = max_context_tokens
        self.usable_tokens = max_context_tokens - RESERVED_COMPLETION_TOKENS

    def estimate_tokens(self, text: str) -> int:
        return max(1, len(text) // APPROX_CHARS_PER_TOKEN)

    def assemble_context(
        self,
        system_prompt: str,
        messages: List[Dict[str, str]],
        summary: Optional[str] = None,
        memories: Optional[List[str]] = None,
        device_context: Optional[Dict[str, Any]] = None
    ) -> List[Dict[str, str]]:
        """Assembles prompt messages while strictly respecting context limits."""
        assembled_system = [system_prompt]

        if device_context:
            assembled_system.append(f"\n[Device Context: {device_context}]")

        if summary:
            assembled_system.append(f"\n[Previous Conversation Summary: {summary}]")

        if memories:
            mem_text = "\n".join(f"- {m}" for m in memories)
            assembled_system.append(f"\n[Relevant Long-Term Memories:\n{mem_text}]")

        full_system_msg = "\n".join(assembled_system)
        budget = self.usable_tokens - self.estimate_tokens(full_system_msg)

        final_messages: List[Dict[str, str]] = [{"role": "system", "content": full_system_msg}]

        # Add recent messages in reverse chronological order until budget exhausted
        kept_messages = []
        for msg in reversed(messages):
            tokens = self.estimate_tokens(msg.get("content", ""))
            if budget - tokens < 0:
                break
            kept_messages.append(msg)
            budget -= tokens

        final_messages.extend(reversed(kept_messages))
        return final_messages
