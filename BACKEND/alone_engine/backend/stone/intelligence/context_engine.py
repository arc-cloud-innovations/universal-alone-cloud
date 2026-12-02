"""Context Engine for Stone Research Core 1.1 (Sections 4 & 29).

Orchestrates conversational reference resolution, follow-up classification,
topic continuity, entity tracking, and builds the unified StoneContext object.
"""
from typing import Optional, List, Dict, Any
from pydantic import BaseModel, Field

from backend.stone.intelligence.intent_engine import IntentEngine, FollowUpType, AnswerType, FollowUpAnalysis
from backend.stone.intelligence.entity_tracker import EntityTracker, EntityNode, EntityResolutionResult
from backend.stone.intelligence.topic_tracker import TopicTracker, TopicState
from backend.stone.core.research_context import PriorResearchContext


class StoneContext(BaseModel):
    conversation_id: str = "default"
    user_question: str
    normalized_question: str
    follow_up_analysis: FollowUpAnalysis
    active_entity: Optional[EntityNode] = None
    topic_state: TopicState
    is_ambiguous: bool = False
    clarification_question: Optional[str] = None
    last_answer_snippet: Optional[str] = None
    target_claims: List[str] = Field(default_factory=list)

    @property
    def needs_clarification(self) -> bool:
        return self.is_ambiguous and bool(self.clarification_question)

    @property
    def clarification_prompt(self) -> Optional[str]:
        return self.clarification_question

    @property
    def follow_up_type(self) -> FollowUpType:
        return self.follow_up_analysis.follow_up_type

    @property
    def resolved_entity(self) -> Optional[str]:
        return self.active_entity.name if self.active_entity else None

    @resolved_entity.setter
    def resolved_entity(self, name: Optional[str]) -> None:
        if name:
            if self.active_entity:
                self.active_entity.name = name
            else:
                self.active_entity = EntityNode(name=name, entity_type="target")
        else:
            self.active_entity = None


    @property
    def resolved_focus(self) -> Optional[str]:
        return self.topic_state.current_focus

    @property
    def primary_topic(self) -> Optional[str]:
        return self.topic_state.primary_topic

    @property
    def previous_focus(self) -> Optional[str]:
        return self.topic_state.previous_focus

    @property
    def active_topics(self) -> List[str]:
        return self.topic_state.secondary_topics

    @property
    def recent_answers(self) -> List[str]:
        return [self.last_answer_snippet] if self.last_answer_snippet else []

    @property
    def active_research_ids(self) -> List[str]:
        return []


class ContextEngine:
    """Central context analysis and reference resolution coordinator."""

    def __init__(
        self,
        entity_tracker: Optional[EntityTracker] = None,
        topic_tracker: Optional[TopicTracker] = None,
        llm_provider: Optional[Any] = None,
    ):
        self.entity_tracker = entity_tracker or EntityTracker()
        self.topic_tracker = topic_tracker or TopicTracker()
        self.llm = llm_provider

    async def analyze_context(
        self,
        question: str,
        conversation_id: str = "default",
        prior_context: Optional[PriorResearchContext] = None,
    ) -> StoneContext:
        """Asynchronously analyzes context, aligning with ResearchEngine."""
        return self.analyze_turn(
            message=question,
            conversation_id=conversation_id,
            prior_context=prior_context,
        )

    def analyze_turn(
        self,
        message: str,
        conversation_id: str = "default",
        prior_context: Optional[PriorResearchContext] = None
    ) -> StoneContext:
        """Analyzes a user message in light of active entities, topics, and follow-up type."""
        text = message.strip()
        has_prior = bool(prior_context and (prior_context.last_topic or prior_context.last_entities))
        last_snippet = prior_context.last_answer_snippet if prior_context else None

        # 1. Follow-up Classification
        follow_up = IntentEngine.classify_follow_up(
            message=text,
            has_prior_context=has_prior,
            last_answer=last_snippet
        )

        # 2. Entity Resolution & Ambiguity Check
        resolution: EntityResolutionResult = self.entity_tracker.resolve_reference(
            query=text,
            conversation_id=conversation_id
        )

        active_entity = resolution.resolved_entity
        if not active_entity and prior_context and prior_context.last_entities:
            # Fallback to last entity from context
            active_entity = self.entity_tracker.register_entity(
                name=prior_context.last_entities[0],
                entity_type="organization" if prior_context.last_entities[0] in ("Google", "Microsoft", "Apple", "Android") else "person",
                conversation_id=conversation_id
            )

        # 3. Topic Tracking & Focus Shift
        topic_state = self.topic_tracker.get_topic_state(conversation_id)
        if active_entity:
            if follow_up.follow_up_type in (FollowUpType.MORE_DETAILS, FollowUpType.ELABORATION):
                focus = topic_state.current_focus or "overview"
            else:
                focus = text[:30]
            topic_state = self.topic_tracker.update_topic(
                conversation_id=conversation_id,
                new_topic=active_entity.name,
                new_focus=focus
            )

        # 4. Normalized Question Formulation
        normalized = text
        if active_entity and active_entity.name.lower() not in text.lower():
            if follow_up.follow_up_type == FollowUpType.MORE_DETAILS:
                normalized = f"Give more detailed information about {active_entity.name} and {topic_state.current_focus or 'background'}"
            elif follow_up.follow_up_type == FollowUpType.CHALLENGE:
                normalized = f"Verify factual accuracy regarding {active_entity.name}: {last_snippet[:100] if last_snippet else text}"
            elif follow_up.follow_up_type == FollowUpType.CORRECTION:
                normalized = f"Re-investigate contradictory or incorrect claims regarding {active_entity.name}"
            else:
                normalized = f"{text} (regarding {active_entity.name})"

        return StoneContext(
            conversation_id=conversation_id,
            user_question=text,
            normalized_question=normalized,
            follow_up_analysis=follow_up,
            active_entity=active_entity,
            topic_state=topic_state,
            is_ambiguous=resolution.is_ambiguous,
            clarification_question=resolution.clarification_question,
            last_answer_snippet=last_snippet,
        )
