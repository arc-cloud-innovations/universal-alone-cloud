"""Entity Tracker and Hierarchy Manager for Stone Research Core 1.1 (Section 6 & 42)."""
import time
import uuid
import re
from typing import Dict, List, Optional, Tuple
from pydantic import BaseModel, Field


class EntityNode(BaseModel):
    entity_id: str = Field(default_factory=lambda: str(uuid.uuid4()))
    name: str
    entity_type: str = "concept"  # "person", "organization", "technology", "product", "concept"
    aliases: List[str] = Field(default_factory=list)
    parent_entity_id: Optional[str] = None
    attributes: Dict[str, str] = Field(default_factory=dict)
    first_seen: float = Field(default_factory=time.time)
    last_seen: float = Field(default_factory=time.time)
    conversation_id: str = "default"
    research_ids: List[str] = Field(default_factory=list)


class EntityResolutionResult(BaseModel):
    resolved_entity: Optional[EntityNode] = None
    is_ambiguous: bool = False
    ambiguous_candidates: List[str] = Field(default_factory=list)
    clarification_question: Optional[str] = None


class EntityTracker:
    """Tracks entity hierarchies, references, and disambiguation across turns."""

    def __init__(self):
        # conversation_id -> List of EntityNode
        self._conversations: Dict[str, List[EntityNode]] = {}

    def register_entity(
        self,
        name: str,
        entity_type: str,
        conversation_id: str = "default",
        parent_name: Optional[str] = None,
        aliases: Optional[List[str]] = None,
        attributes: Optional[Dict[str, str]] = None,
        research_id: Optional[str] = None
    ) -> EntityNode:
        """Registers or updates an active entity in the conversation graph."""
        nodes = self._conversations.setdefault(conversation_id, [])

        # Check existing by name or alias
        for node in nodes:
            if node.name.lower() == name.lower() or name.lower() in [a.lower() for a in node.aliases]:
                node.last_seen = time.time()
                if aliases:
                    for a in aliases:
                        if a not in node.aliases:
                            node.aliases.append(a)
                if attributes:
                    node.attributes.update(attributes)
                if research_id and research_id not in node.research_ids:
                    node.research_ids.append(research_id)
                return node

        parent_id = None
        if parent_name:
            for node in nodes:
                if node.name.lower() == parent_name.lower():
                    parent_id = node.entity_id
                    break

        new_node = EntityNode(
            name=name,
            entity_type=entity_type,
            aliases=aliases or [],
            parent_entity_id=parent_id,
            attributes=attributes or {},
            conversation_id=conversation_id,
            research_ids=[research_id] if research_id else []
        )
        nodes.append(new_node)
        return new_node

    def resolve_reference(
        self,
        query: str,
        conversation_id: str = "default"
    ) -> EntityResolutionResult:
        """Resolves pronouns or partial mentions to an active entity.
        Returns ambiguity flag and clarification prompt if multiple plausible candidates exist.
        """
        nodes = self._conversations.get(conversation_id, [])
        if not nodes:
            return EntityResolutionResult()

        text_lower = query.lower()

        # Check for explicit mention first
        for node in reversed(nodes):
            if node.name.lower() in text_lower or any(a.lower() in text_lower for a in node.aliases):
                return EntityResolutionResult(resolved_entity=node)

        # Pronoun disambiguation: Person ("he", "him", "his", "she", "her")
        person_pronoun = bool(re.search(r"\b(he|him|his|she|her)\b", text_lower))
        org_pronoun = bool(re.search(r"\b(it|its|the company|the organization)\b", text_lower))

        if person_pronoun:
            person_candidates = [n for n in nodes if n.entity_type == "person"]
            if len(person_candidates) == 1:
                return EntityResolutionResult(resolved_entity=person_candidates[0])
            elif len(person_candidates) > 1:
                # Ambiguous! Section 42 requirement: Ask clarification instead of guessing
                names = [p.name for p in person_candidates]
                names_str = " or ".join(names)
                return EntityResolutionResult(
                    is_ambiguous=True,
                    ambiguous_candidates=names,
                    clarification_question=f"Which person are you referring to: {names_str}?"
                )

        if org_pronoun:
            org_candidates = [n for n in nodes if n.entity_type in ("organization", "technology", "product")]
            if len(org_candidates) == 1:
                return EntityResolutionResult(resolved_entity=org_candidates[0])
            elif len(org_candidates) > 1:
                # Check most recently seen org
                sorted_orgs = sorted(org_candidates, key=lambda x: x.last_seen, reverse=True)
                # If the top two were seen at very different times, pick recent, else clarify
                if sorted_orgs[0].last_seen - sorted_orgs[1].last_seen > 10.0:
                    return EntityResolutionResult(resolved_entity=sorted_orgs[0])
                else:
                    names = [o.name for o in sorted_orgs[:2]]
                    return EntityResolutionResult(
                        is_ambiguous=True,
                        ambiguous_candidates=names,
                        clarification_question=f"Which organization do you mean: {' or '.join(names)}?"
                    )

        # Fallback to most recent entity if "that" or "more"
        if re.search(r"\b(that|this|more)\b", text_lower) and nodes:
            return EntityResolutionResult(resolved_entity=nodes[-1])

        return EntityResolutionResult()

    def get_active_entities(self, conversation_id: str = "default") -> List[EntityNode]:
        return list(self._conversations.get(conversation_id, []))
