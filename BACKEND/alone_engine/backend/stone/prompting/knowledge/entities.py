"""
Stone Knowledge Graph - Entities
================================
Defines NamedEntity representations and entity recognition helpers (Section 14).
"""

from typing import List, Dict, Any, Optional
from pydantic import BaseModel, Field
import uuid


class NamedEntity(BaseModel):
    """Named entity with aliases and attributes."""
    entity_id: str = Field(default_factory=lambda: f"ent_{uuid.uuid4().hex[:8]}")
    name: str
    category: str = "general"  # organization, person, technology, concept, project
    aliases: List[str] = Field(default_factory=list)
    attributes: Dict[str, Any] = Field(default_factory=dict)
    confidence: float = 0.95


class EntityExtractor:
    """Extracts entities and resolves aliases against known entities."""

    KNOWN_ENTITIES = {
        "google": NamedEntity(name="Google", category="organization", aliases=["google inc", "alphabet"]),
        "sundar pichai": NamedEntity(name="Sundar Pichai", category="person", aliases=["sundar", "pichai", "google ceo"]),
        "alone": NamedEntity(name="ALONE", category="project", aliases=["alone assistant", "alone project"]),
        "stone": NamedEntity(name="Stone", category="technology", aliases=["stone core", "stone engine"]),
        "gemini": NamedEntity(name="Gemini", category="technology", aliases=["google gemini", "gemini ai"]),
        "chatgpt": NamedEntity(name="ChatGPT", category="technology", aliases=["openai chatgpt", "gpt-4"]),
        "youtube": NamedEntity(name="YouTube", category="product", aliases=["yt"]),
        "apple": NamedEntity(name="Apple", category="organization", aliases=["apple inc", "aapl"]),
    }

    @classmethod
    def extract_entities(cls, text: str) -> List[NamedEntity]:
        """Extracts recognizable entities from text."""
        lower = text.lower()
        extracted: List[NamedEntity] = []

        for key, entity in cls.KNOWN_ENTITIES.items():
            if key in lower or any(alias in lower for alias in entity.aliases):
                extracted.append(entity)

        return extracted
