"""
ALONE Knowledge Gap Detector.
AKAI Component: Identifies missing, outdated, or unverified world knowledge before generation.
"""

from __future__ import annotations

import logging
import re
from typing import Any, Dict, List, Optional, Tuple

from .models import (
    KnowledgeCategory,
    KnowledgeEntity,
    KnowledgeGapAnalysis,
    KnowledgeState,
)

logger = logging.getLogger("alone.mistral.gap_detector")

# Clean-up patterns for entity extraction
ENTITY_QUERY_PATTERNS = [
    r"^who (?:is|was) (?:the )?(?:ceo|founder|founders|co-founder|co-founders|director|directors|president|pm|prime minister|chairman|head) of (?:the )?(.+)",
    r"^who founded (?:the )?(.+)",
    r"^(?:who are the )?founders of (?:the )?(.+)",
    r"^(?:where is )?(?:the )?headquarters of (?:the )?(.+)",
    r"^(.+?)\s+(?:ceo|founder|directors?|headquarters|products?|services?)\??$",
    r"^(?:tell me about|tell me regarding|what do you know about|information about|overview of|explain|who is|what is|define)\s+(?:the\s+)?(.+)",
]

ATTRIBUTE_EXTRACTORS: List[Tuple[str, str]] = [
    (r"\b(?:ceo|chief executive)\b", "ceo"),
    (r"\b(?:founder|founders|founded|founded by|co-founder|co-founders)\b", "founders"),
    (r"\b(?:founded in|founded year|inception)\b", "founded_year"),
    (r"\b(?:director|directors|board)\b", "directors"),
    (r"\b(?:headquarter|headquarters|hq|located in|based in)\b", "headquarters"),
    (r"\b(?:service|services|products|offerings)\b", "services"),
    (r"\b(?:overview|tell me about|explain|who is|what is|summary)\b", "overview"),
]


class KnowledgeGapDetector:
    """Detects knowledge gaps and determines whether autonomous acquisition is required."""

    @classmethod
    def extract_target_entity(cls, query: str, context_entity: Optional[str] = None) -> Tuple[Optional[str], KnowledgeCategory, Optional[str]]:
        """
        Extracts the target entity, its category, and requested attribute from a natural language query.
        """
        q = (query or "").strip()
        ql = q.lower()

        # 1. Resolve requested attribute
        requested_attr = "overview"
        for pattern, attr_name in ATTRIBUTE_EXTRACTORS:
            if re.search(pattern, ql):
                requested_attr = attr_name
                break

        # 2. Check pronoun / coreference resolution
        if re.search(r"\b(?:it|its|their|this company|that company|the company)\b", ql) and context_entity:
            return context_entity.strip(), KnowledgeCategory.COMPANY, requested_attr

        # 3. Match extraction regexes
        candidate_entity = None
        for pat in ENTITY_QUERY_PATTERNS:
            m = re.match(pat, ql, flags=re.IGNORECASE)
            if m:
                candidate_entity = m.group(1).strip(" ?.")
                break

        if not candidate_entity:
            # Fallback heuristic: check if query looks like "Company name" or "Entity overview"
            cleaned = re.sub(r"^(?:who is|what is|tell me about)\s+", "", ql).strip(" ?.")
            if cleaned and len(cleaned.split()) <= 4:
                candidate_entity = cleaned

        if not candidate_entity and context_entity:
            candidate_entity = context_entity

        if not candidate_entity:
            return None, KnowledgeCategory.GENERAL, requested_attr

        # 4. Clean candidate entity
        clean_name = re.sub(r"\b(?:company|corporation|corp|inc|limited|ltd|pvt|co|technologies|solutions)\b", "", candidate_entity, flags=re.IGNORECASE).strip()
        if not clean_name:
            clean_name = candidate_entity

        # Categorize
        category = KnowledgeCategory.COMPANY
        if any(term in ql for term in ["language", "framework", "protocol", "algorithm", "technology", "library"]):
            category = KnowledgeCategory.TECHNOLOGY
        elif any(term in ql for term in ["person", "who is", "author", "scientist", "engineer", "leader"]):
            category = KnowledgeCategory.PERSON
        elif any(term in ql for term in ["concept", "principle", "law", "theory"]):
            category = KnowledgeCategory.CONCEPT

        return clean_name.title(), category, requested_attr

    @classmethod
    def detect_gap(
        cls,
        query: str,
        context_entity: Optional[str] = None,
        knowledge_store: Optional[Any] = None,
    ) -> KnowledgeGapAnalysis:
        """
        Performs rigorous knowledge gap analysis against the General Knowledge Base.
        """
        target_entity, category, req_attr = cls.extract_target_entity(query, context_entity)

        if not target_entity:
            return KnowledgeGapAnalysis(
                query=query,
                target_entity=None,
                target_category=KnowledgeCategory.GENERAL,
                requested_attribute=None,
                state=KnowledgeState.UNKNOWN,
                needs_research=False,
                reasoning="No specific world entity identified in query.",
            )

        # Check knowledge store if available
        existing_entity: Optional[KnowledgeEntity] = None
        if knowledge_store is not None and hasattr(knowledge_store, "get_entity"):
            existing_entity = knowledge_store.get_entity(target_entity)

        if existing_entity:
            # Entity exists in General Knowledge Base
            if req_attr == "overview":
                return KnowledgeGapAnalysis(
                    query=query,
                    target_entity=existing_entity.entity_name,
                    target_category=existing_entity.category,
                    requested_attribute=req_attr,
                    state=KnowledgeState.KNOWN_AND_CURRENT,
                    needs_research=False,
                    existing_facts={k: v.value for k, v in existing_entity.facts.items()},
                    reasoning=f"Entity '{existing_entity.entity_name}' is fully verified and available in General Knowledge Base.",
                )

            # Specific attribute requested
            if req_attr in existing_entity.facts:
                return KnowledgeGapAnalysis(
                    query=query,
                    target_entity=existing_entity.entity_name,
                    target_category=existing_entity.category,
                    requested_attribute=req_attr,
                    state=KnowledgeState.KNOWN_AND_CURRENT,
                    needs_research=False,
                    existing_facts={req_attr: existing_entity.facts[req_attr].value},
                    reasoning=f"Requested attribute '{req_attr}' for '{existing_entity.entity_name}' is verified.",
                )
            else:
                return KnowledgeGapAnalysis(
                    query=query,
                    target_entity=existing_entity.entity_name,
                    target_category=existing_entity.category,
                    requested_attribute=req_attr,
                    state=KnowledgeState.PARTIALLY_KNOWN,
                    needs_research=True,
                    existing_facts={k: v.value for k, v in existing_entity.facts.items()},
                    reasoning=f"Entity '{existing_entity.entity_name}' is known, but attribute '{req_attr}' is missing. Acquisition required.",
                )

        # Entity not found in General Knowledge Base -> Unknown -> Autonomous Research Required
        return KnowledgeGapAnalysis(
            query=query,
            target_entity=target_entity,
            target_category=category,
            requested_attribute=req_attr,
            state=KnowledgeState.UNKNOWN,
            needs_research=True,
            existing_facts={},
            reasoning=f"Entity '{target_entity}' is unknown to current General Knowledge Base. Autonomous acquisition required.",
        )
