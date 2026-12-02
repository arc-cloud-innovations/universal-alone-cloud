"""Topic Tracker for Stone Research Core 1.1 (Section 7).

Tracks primary topic, secondary topics, and transitions between current and previous focus.
"""
from typing import Dict, List, Optional
from pydantic import BaseModel, Field


class TopicState(BaseModel):
    primary_topic: Optional[str] = None
    secondary_topics: List[str] = Field(default_factory=list)
    current_focus: Optional[str] = None
    previous_focus: Optional[str] = None


class TopicTracker:
    """Maintains active conversation thematic structure across turns."""

    def __init__(self):
        # conversation_id -> TopicState
        self._states: Dict[str, TopicState] = {}

    def get_topic_state(self, conversation_id: str = "default") -> TopicState:
        return self._states.setdefault(conversation_id, TopicState())

    def update_topic(
        self,
        conversation_id: str,
        new_topic: str,
        new_focus: Optional[str] = None
    ) -> TopicState:
        state = self.get_topic_state(conversation_id)

        # If primary topic is changing
        if not state.primary_topic:
            state.primary_topic = new_topic
        elif state.primary_topic.lower() != new_topic.lower():
            if state.primary_topic not in state.secondary_topics:
                state.secondary_topics.append(state.primary_topic)
            state.primary_topic = new_topic

        # Shift focus
        if new_focus:
            if state.current_focus and state.current_focus.lower() != new_focus.lower():
                state.previous_focus = state.current_focus
            state.current_focus = new_focus

        return state

    def shift_focus(self, conversation_id: str, new_focus: str) -> TopicState:
        state = self.get_topic_state(conversation_id)
        state.previous_focus = state.current_focus
        state.current_focus = new_focus
        return state
