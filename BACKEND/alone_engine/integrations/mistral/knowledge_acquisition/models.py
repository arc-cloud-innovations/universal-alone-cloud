"""
ALONE Autonomous Knowledge Acquisition Intelligence (AKAI) - Core Models & Schemas.
"""

from __future__ import annotations

import enum
from dataclasses import dataclass, field
from datetime import datetime, timezone
from typing import Any, Dict, List, Optional


class KnowledgeState(str, enum.Enum):
    KNOWN_AND_CURRENT = "KNOWN_AND_CURRENT"
    KNOWN_BUT_NEEDS_VERIFICATION = "KNOWN_BUT_NEEDS_VERIFICATION"
    PARTIALLY_KNOWN = "PARTIALLY_KNOWN"
    UNKNOWN = "UNKNOWN"
    OUTDATED = "OUTDATED"
    CONFLICTING_INFORMATION = "CONFLICTING_INFORMATION"


class KnowledgeCategory(str, enum.Enum):
    COMPANY = "company"
    PERSON = "person"
    TECHNOLOGY = "technology"
    PRODUCT = "product"
    SCIENCE = "science"
    CIVIC = "civic"
    CONCEPT = "concept"
    GENERAL = "general"


class SourceReliabilityTier(str, enum.Enum):
    TIER_1_PRIMARY = "TIER_1_PRIMARY"        # Wikipedia REST, Official Portals, Regulatory Filings
    TIER_2_AUTHORITATIVE = "TIER_2_AUTHORITATIVE" # Reuters, Bloomberg, TechCrunch, Major News
    TIER_3_SECONDARY = "TIER_3_SECONDARY"    # Web Aggregators, General Articles, RSS
    TIER_4_UNVERIFIED = "TIER_4_UNVERIFIED"  # Raw user forums, social media, unverified text


class VerificationStatus(str, enum.Enum):
    VERIFIED = "VERIFIED"
    PARTIALLY_VERIFIED = "PARTIALLY_VERIFIED"
    UNVERIFIED = "UNVERIFIED"
    CONFLICTING = "CONFLICTING"
    REFUTED = "REFUTED"


@dataclass
class SourceCitation:
    source_name: str
    url: str
    tier: SourceReliabilityTier
    retrieved_at: str
    snippet: str = ""
    author: Optional[str] = None
    publish_date: Optional[str] = None

    def to_dict(self) -> Dict[str, Any]:
        return {
            "source_name": self.source_name,
            "url": self.url,
            "tier": self.tier.value,
            "retrieved_at": self.retrieved_at,
            "snippet": self.snippet,
            "author": self.author,
            "publish_date": self.publish_date,
        }


@dataclass
class FactClaim:
    attribute: str       # e.g. "founders", "ceo", "headquarters", "description", "services"
    value: str
    confidence: float
    verification_status: VerificationStatus
    supporting_sources: List[str] = field(default_factory=list)
    last_verified_at: Optional[str] = None

    def to_dict(self) -> Dict[str, Any]:
        return {
            "attribute": self.attribute,
            "value": self.value,
            "confidence": round(self.confidence, 3),
            "verification_status": self.verification_status.value,
            "supporting_sources": self.supporting_sources,
            "last_verified_at": self.last_verified_at,
        }


@dataclass
class KnowledgeEntity:
    entity_id: str                          # e.g. "company:bharti_airtel"
    entity_name: str                        # e.g. "Bharti Airtel"
    category: KnowledgeCategory
    description: str
    aliases: List[str] = field(default_factory=list)
    facts: Dict[str, FactClaim] = field(default_factory=dict)
    sources: List[SourceCitation] = field(default_factory=list)
    verification_status: VerificationStatus = VerificationStatus.VERIFIED
    overall_confidence: float = 0.95
    version: int = 1
    created_at: str = field(default_factory=lambda: datetime.now(timezone.utc).isoformat())
    last_verified_at: str = field(default_factory=lambda: datetime.now(timezone.utc).isoformat())
    next_review_at: Optional[str] = None

    def to_dict(self) -> Dict[str, Any]:
        return {
            "entity_id": self.entity_id,
            "entity_name": self.entity_name,
            "category": self.category.value,
            "description": self.description,
            "aliases": self.aliases,
            "facts": {k: v.to_dict() for k, v in self.facts.items()},
            "sources": [s.to_dict() for s in self.sources],
            "verification_status": self.verification_status.value,
            "overall_confidence": round(self.overall_confidence, 3),
            "version": self.version,
            "created_at": self.created_at,
            "last_verified_at": self.last_verified_at,
            "next_review_at": self.next_review_at,
        }

    def format_editorial_overview(self) -> str:
        """Generates a polished, authoritative editorial overview of this entity."""
        parts = [self.description]

        # Add key structured facts if available
        fact_lines = []
        if "founders" in self.facts:
            fact_lines.append(f"• Founders: {self.facts['founders'].value}")
        if "founded_year" in self.facts:
            fact_lines.append(f"• Founded: {self.facts['founded_year'].value}")
        if "ceo" in self.facts:
            fact_lines.append(f"• Leadership: {self.facts['ceo'].value}")
        if "headquarters" in self.facts:
            fact_lines.append(f"• Headquarters: {self.facts['headquarters'].value}")
        if "services" in self.facts:
            fact_lines.append(f"• Key Services: {self.facts['services'].value}")

        if fact_lines:
            parts.append("\n" + "\n".join(fact_lines))

        return "\n".join(parts)


@dataclass
class KnowledgeGapAnalysis:
    query: str
    target_entity: Optional[str]
    target_category: KnowledgeCategory
    requested_attribute: Optional[str]
    state: KnowledgeState
    needs_research: bool
    existing_facts: Dict[str, Any] = field(default_factory=dict)
    reasoning: str = ""

    def to_dict(self) -> Dict[str, Any]:
        return {
            "query": self.query,
            "target_entity": self.target_entity,
            "target_category": self.target_category.value,
            "requested_attribute": self.requested_attribute,
            "state": self.state.value,
            "needs_research": self.needs_research,
            "existing_facts": self.existing_facts,
            "reasoning": self.reasoning,
        }
