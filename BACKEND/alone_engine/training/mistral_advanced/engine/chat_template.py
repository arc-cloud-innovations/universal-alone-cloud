"""ALONE Chat Template and Tokenization Utilities for Mistral Instruct v0.3.
Enforces standard Mistral [INST] ... [/INST] delimiter formatting while supporting
ALONE's deep reasoning (<thought>) and deterministic JSON tool calling.
"""

from typing import List, Dict, Tuple, Any

B_INST, E_INST = "[INST]", "[/INST]"
B_SYS, E_SYS = "<<SYS>>\n", "\n<</SYS>>\n\n"
B_THOUGHT, E_THOUGHT = "<thought>\n", "\n</thought>"

class AloneChatTemplate:
    """Manages prompt compilation and tokenization boundaries for ALONE Mistral models."""

    @staticmethod
    def format_messages(messages: List[Dict[str, str]]) -> str:
        """Formats a conversation into Mistral Instruct v0.3 format with ALONE extensions.
        
        Args:
            messages: List of dicts with 'role' ('system', 'user', 'assistant') and 'content'.
            
        Returns:
            Compiled string formatted with [INST] ... [/INST] tags.
        """
        system_prompt = ""
        user_turns = []
        assistant_turns = []

        formatted_conversation = ""

        # Extract system prompt if present
        if messages and messages[0]["role"] == "system":
            system_prompt = messages[0]["content"].strip()
            messages = messages[1:]

        first_user = True
        for msg in messages:
            role = msg["role"]
            content = msg["content"].strip()

            if role == "user":
                if first_user and system_prompt:
                    formatted_conversation += f"<s>{B_INST} {B_SYS}{system_prompt}{E_SYS}{content} {E_INST} "
                    first_user = False
                else:
                    formatted_conversation += f"{B_INST} {content} {E_INST} "
            elif role == "assistant":
                formatted_conversation += f"{content}</s> "

        return formatted_conversation.strip()

    @staticmethod
    def split_prompt_and_response(messages: List[Dict[str, str]]) -> Tuple[str, str]:
        """Separates the context/prompt prefix from the final assistant response.
        Used for response-only loss masking during training.
        """
        if not messages or messages[-1]["role"] != "assistant":
            raise ValueError("Last message in training sample must be from 'assistant'.")

        prompt_messages = messages[:-1]
        assistant_message = messages[-1]["content"].strip()

        # Format prompt up to the start of assistant response
        system_prompt = ""
        if prompt_messages and prompt_messages[0]["role"] == "system":
            system_prompt = prompt_messages[0]["content"].strip()
            prompt_messages = prompt_messages[1:]

        prompt_str = ""
        first_user = True
        for msg in prompt_messages:
            role = msg["role"]
            content = msg["content"].strip()
            if role == "user":
                if first_user and system_prompt:
                    prompt_str += f"<s>{B_INST} {B_SYS}{system_prompt}{E_SYS}{content} {E_INST} "
                    first_user = False
                else:
                    prompt_str += f"{B_INST} {content} {E_INST} "
            elif role == "assistant":
                prompt_str += f"{content}</s> "

        return prompt_str.strip(), f"{assistant_message}</s>"

