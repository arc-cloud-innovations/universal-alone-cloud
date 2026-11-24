"""
Stone Knowledge Graph & Reference Resolver
==========================================
Maintains in-memory entity-attribute relationships and resolves pronouns across conversations (Sections 7, 14, 34).
"""

from typing import Dict, Any, Optional, List, Tuple
import re
from backend.stone.prompting.knowledge.entities import NamedEntity
from backend.stone.prompting.knowledge.relations import EntityRelation, Fact


class StoneKnowledgeGraph:
    """In-memory knowledge graph representing entities, attributes, and relationships."""

    def __init__(self):
        self.entities: Dict[str, NamedEntity] = {}
        self.relations: List[EntityRelation] = []
        self.facts: Dict[str, Dict[str, Fact]] = {}
        self._seed_baseline_graph()

    def _seed_baseline_graph(self) -> None:
        """Seeds canonical facts (Section 14)."""
        self.add_fact("Google", "CEO", "Sundar Pichai", "official")
        self.add_fact("Google", "Founded", "1998", "official")
        self.add_fact("Google", "Headquarters", "Mountain View, California", "official")
        self.add_fact("Google", "Products", ["Search", "Android", "Gemini", "YouTube"], "official")

        self.add_fact("Sundar Pichai", "Role", "CEO of Alphabet and Google", "official")
        self.add_fact("Sundar Pichai", "Organization", "Google", "official")

        self.add_fact("Apple", "CEO", "Tim Cook", "official")
        self.add_fact("Apple", "Products", ["iPhone", "Mac", "iPad"], "official")

        self.add_fact("ALONE", "Platform", "Android", "internal_project")
        self.add_fact("ALONE", "Language", "Kotlin", "internal_project")
        self.add_fact("ALONE", "AICore", "Stone", "internal_project")

    def add_fact(self, entity: str, attribute: str, value: Any, source: str = "general") -> None:
        ent_key = entity.lower()
        if ent_key not in self.facts:
            self.facts[ent_key] = {}
        self.facts[ent_key][attribute.lower()] = Fact(
            entity=entity,
            attribute=attribute,
            value=value,
            source=source
        )

    def get_fact(self, entity: str, attribute: str) -> Optional[Fact]:
        return self.facts.get(entity.lower(), {}).get(attribute.lower())

    def get_entity_attributes(self, entity: str) -> Dict[str, Any]:
        return {k: f.value for k, f in self.facts.get(entity.lower(), {}).items()}


class ReferenceResolver:
    """Resolves pronouns and vague references based on active conversation context (Section 7 & 34)."""

    PRONOUNS_PERSON = ["he", "him", "his", "she", "her"]
    PRONOUNS_THING = ["it", "its", "that", "this", "them"]

    @classmethod
    def resolve_reference(
        cls,
        text: str,
        context: Optional[Dict[str, Any]] = None,
        graph: Optional[StoneKnowledgeGraph] = None
    ) -> Tuple[str, Optional[str], Optional[str]]:
        """
        Resolves pronouns in user prompt into concrete entities and topics.
        Returns:
            (resolved_text: str, resolved_entity: Optional[str], resolved_attribute: Optional[str])
        """
        lower = text.lower().strip()
        last_entity = (context.get("current_entity") or context.get("last_topic") or context.get("last_entity") or "") if context else ""
        last_topic = (context.get("last_topic") or "") if context else ""

        resolved_text = text
        resolved_entity = None
        resolved_attribute = None

        # 1. "What about its revenue?" or "its revenue" -> Entity = last_entity, attribute = revenue
        m_attr = re.search(r"\b(?:its|his|her|their|that)\s+([a-zA-Z0-9_\s]+)", lower)
        if m_attr and last_entity:
            attr = m_attr.group(1).rstrip("?.!").strip()
            resolved_entity = last_entity
            resolved_attribute = attr
            resolved_text = re.sub(r"\b(?:its|his|her|their|that)\b", f"{last_entity}'s", text, flags=re.IGNORECASE)
            return resolved_text, resolved_entity, resolved_attribute

        # 2. "Tell me about his career" / "his career" where last_entity is a person
        if any(re.search(r"\b" + p + r"\b", lower) for p in cls.PRONOUNS_PERSON) and last_entity:
            resolved_entity = last_entity
            resolved_text = re.sub(r"\b(?:he|him|his)\b", last_entity, text, flags=re.IGNORECASE)
            return resolved_text, resolved_entity, None

        # 3. "Tell me more about it" / "it" -> replace with last_topic or last_entity
        if any(re.search(r"\b" + p + r"\b", lower) for p in cls.PRONOUNS_THING) and (last_entity or last_topic):
            target = last_entity or last_topic
            resolved_entity = target
            resolved_text = re.sub(r"\b(?:it|that|this)\b", target, text, flags=re.IGNORECASE)
            return resolved_text, resolved_entity, None

        return resolved_text, None, None


# Global singleton graph
default_knowledge_graph = StoneKnowledgeGraph()
