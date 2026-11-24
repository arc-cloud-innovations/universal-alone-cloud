"""
Unified Memory Manager
======================
Coordinates working memory, active conversation memory, and long-term memory.
"""

from typing import Dict, Any, List, Optional
from backend.memory.working_memory import WorkingMemory
from backend.memory.conversation_memory import ConversationMemory
from backend.memory.long_term_memory import LongTermMemory
from backend.memory.retrieval import MemoryRetriever
from backend.memory.context import ContextEngine


class MemoryManager:
    """Central gateway to ALONE's multi-tiered memory architecture."""

    def __init__(self):
        self.working = WorkingMemory()
        self.conversations: Dict[str, ConversationMemory] = {}
        self.active_conversation_id: Optional[str] = None
        self.long_term = LongTermMemory()
        self.context_engine = ContextEngine()

    def get_or_create_conversation(self, conversation_id: Optional[str] = None) -> ConversationMemory:
        if not conversation_id:
            convo = ConversationMemory()
            self.conversations[convo.id] = convo
            self.active_conversation_id = convo.id
            return convo

        if conversation_id not in self.conversations:
            self.conversations[conversation_id] = ConversationMemory(conversation_id)

        self.active_conversation_id = conversation_id
        return self.conversations[conversation_id]

    def build_prompt_context(
        self,
        system_prompt: str,
        current_query: str,
        conversation_id: Optional[str] = None,
        device_context: Optional[Dict[str, Any]] = None
    ) -> List[Dict[str, str]]:
        convo = self.get_or_create_conversation(conversation_id)

        # Check if conversation needs compaction
        if convo.should_compact():
            convo.compact()

        # Retrieve relevant memories
        relevant_mems = MemoryRetriever.retrieve_relevant(current_query, self.long_term.get_all())

        return self.context_engine.assemble_context(
            system_prompt=system_prompt,
            messages=convo.get_messages(),
            summary=convo.summary,
            memories=relevant_mems,
            device_context=device_context
        )
