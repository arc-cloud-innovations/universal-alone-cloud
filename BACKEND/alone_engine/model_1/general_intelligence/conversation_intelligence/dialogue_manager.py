"""ALONE Model 1 — Dialogue Manager.
Coordinates turn-by-turn dialogue transitions, detects incomplete queries,
and handles clarification prompts.
"""

from typing import Dict, Any, Optional, List
from model_1.general_intelligence.data.conversation_schemas import DialogueState, ConversationTurn
from model_1.general_intelligence.conversation_intelligence.language_understanding import LanguageUnderstanding


class DialogueManager:
    """Manages dialogue state and conversational consistency."""

    def __init__(self):
        self.states: Dict[str, DialogueState] = {}

    def get_state(self, conversation_id: str) -> DialogueState:
        if conversation_id not in self.states:
            self.states[conversation_id] = DialogueState()
        return self.states[conversation_id]

    def update_dialogue(
        self,
        conversation_id: str,
        user_utterance: str,
        nlu_result: Dict[str, Any],
        is_incomplete: bool
    ) -> DialogueState:
        """Updates dialogue state for an ongoing conversation turn."""
        state = self.get_state(conversation_id)
        state.turn_count += 1
        state.last_intent = nlu_result.get("intent")
        
        if nlu_result.get("entity"):
            state.current_topic = nlu_result.get("entity")

        if is_incomplete:
            state.is_complete = False
            state.missing_information = "The message appears to be incomplete. Please finish your thought."
        else:
            state.is_complete = True
            state.missing_information = None

        return state

    def generate_clarification_prompt(self, state: DialogueState) -> Optional[str]:
        """Generates a clarification request if information is missing or incomplete."""
        if not state.is_complete:
            return (
                "Your question seems incomplete. Could you please provide more details "
                "or finish your sentence so I can assist you accurately?"
            )
        return None

