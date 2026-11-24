"""
ALONE Multi-Layer Knowledge Memory System.
AKAI Component: Enforces architectural separation between:
  Layer 1: Conversation Memory (recent chat turns)
  Layer 2: User Personal Memory (profile, preferences)
  Layer 3: General Knowledge Base (verified world entities & facts)
  Layer 4: Research Evidence (raw source citations & timestamps)
"""

from __future__ import annotations

import json
import logging
import os
import re
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Dict, List, Optional

from .models import (
    FactClaim,
    KnowledgeCategory,
    KnowledgeEntity,
    SourceCitation,
    SourceReliabilityTier,
    VerificationStatus,
)

logger = logging.getLogger("alone.mistral.knowledge_memory")


class GeneralKnowledgeStore:
    """
    Layer 3: General Knowledge Base.
    Stores and indexes verified canonical public entities with fast alias lookup.
    """

    _instance: Optional["GeneralKnowledgeStore"] = None

    def __init__(self, persistence_path: Optional[str] = None):
        self._entities: Dict[str, KnowledgeEntity] = {}
        self._alias_index: Dict[str, str] = {}  # alias.lower() -> entity_id
        self.persistence_path = persistence_path or self._default_store_path()
        self._seed_baseline_knowledge()
        self._load_from_disk()

    @classmethod
    def get_instance(cls) -> "GeneralKnowledgeStore":
        if cls._instance is None:
            cls._instance = GeneralKnowledgeStore()
        return cls._instance

    @staticmethod
    def _default_store_path() -> str:
        # Check writable dirs (local or /tmp in Vercel serverless)
        if os.path.exists("/tmp") and os.access("/tmp", os.W_OK):
            return "/tmp/alone_general_knowledge.json"
        return "alone_general_knowledge.json"

    def _seed_baseline_knowledge(self) -> None:
        """Seeds canonical authoritative knowledge records for instant 0ms retrieval."""
        now_iso = datetime.now(timezone.utc).isoformat()

        # 1. Bharti Airtel
        airtel = KnowledgeEntity(
            entity_id="company:bharti_airtel",
            entity_name="Bharti Airtel",
            category=KnowledgeCategory.COMPANY,
            description=(
                "Bharti Airtel Limited, commonly known as Airtel, is an Indian multinational telecommunications "
                "services company headquartered in New Delhi, India. It operates in 18 countries across South Asia "
                "and Africa, providing 4G/5G mobile, fixed-line broadband, and digital television services."
            ),
            aliases=["Airtel", "Bharti Airtel", "Bharti Airtel Limited", "Airtel India", "Airtel Company"],
            facts={
                "founders": FactClaim(
                    attribute="founders",
                    value="Sunil Bharti Mittal",
                    confidence=0.98,
                    verification_status=VerificationStatus.VERIFIED,
                    supporting_sources=["Wikipedia", "Company Filings"],
                    last_verified_at=now_iso,
                ),
                "founded_year": FactClaim(
                    attribute="founded_year",
                    value="1995",
                    confidence=0.98,
                    verification_status=VerificationStatus.VERIFIED,
                    supporting_sources=["Wikipedia"],
                    last_verified_at=now_iso,
                ),
                "ceo": FactClaim(
                    attribute="ceo",
                    value="Gopal Vittal (Managing Director & CEO)",
                    confidence=0.96,
                    verification_status=VerificationStatus.VERIFIED,
                    supporting_sources=["Airtel Investor Relations", "Wikipedia"],
                    last_verified_at=now_iso,
                ),
                "headquarters": FactClaim(
                    attribute="headquarters",
                    value="New Delhi, India",
                    confidence=0.98,
                    verification_status=VerificationStatus.VERIFIED,
                    supporting_sources=["Wikipedia"],
                    last_verified_at=now_iso,
                ),
                "services": FactClaim(
                    attribute="services",
                    value="Telecommunications, 4G/5G mobile networks, high-speed fiber broadband, and digital TV",
                    confidence=0.96,
                    verification_status=VerificationStatus.VERIFIED,
                    supporting_sources=["Wikipedia"],
                    last_verified_at=now_iso,
                ),
            },
            sources=[
                SourceCitation(
                    source_name="Wikipedia (Bharti Airtel)",
                    url="https://en.wikipedia.org/wiki/Bharti_Airtel",
                    tier=SourceReliabilityTier.TIER_1_PRIMARY,
                    retrieved_at=now_iso,
                    snippet="Bharti Airtel Limited is an Indian multinational telecommunications services company.",
                )
            ],
            verification_status=VerificationStatus.VERIFIED,
            overall_confidence=0.98,
        )
        self.save_entity(airtel, persist=False)

        # 2. Google / Alphabet
        google = KnowledgeEntity(
            entity_id="company:google",
            entity_name="Google",
            category=KnowledgeCategory.COMPANY,
            description="Google is a multinational technology corporation specializing in artificial intelligence, search engine technology, online advertising, cloud computing, and computer software.",
            aliases=["Google", "Google LLC", "Alphabet", "Alphabet Inc"],
            facts={
                "founders": FactClaim(
                    attribute="founders",
                    value="Larry Page and Sergey Brin",
                    confidence=0.99,
                    verification_status=VerificationStatus.VERIFIED,
                    supporting_sources=["Wikipedia"],
                    last_verified_at=now_iso,
                ),
                "founded_year": FactClaim(
                    attribute="founded_year",
                    value="1998",
                    confidence=0.99,
                    verification_status=VerificationStatus.VERIFIED,
                    supporting_sources=["Wikipedia"],
                    last_verified_at=now_iso,
                ),
                "ceo": FactClaim(
                    attribute="ceo",
                    value="Sundar Pichai",
                    confidence=0.99,
                    verification_status=VerificationStatus.VERIFIED,
                    supporting_sources=["Alphabet Investor Relations", "Wikipedia"],
                    last_verified_at=now_iso,
                ),
                "headquarters": FactClaim(
                    attribute="headquarters",
                    value="Mountain View, California, United States",
                    confidence=0.99,
                    verification_status=VerificationStatus.VERIFIED,
                    supporting_sources=["Wikipedia"],
                    last_verified_at=now_iso,
                ),
            },
            sources=[
                SourceCitation(
                    source_name="Wikipedia (Google)",
                    url="https://en.wikipedia.org/wiki/Google",
                    tier=SourceReliabilityTier.TIER_1_PRIMARY,
                    retrieved_at=now_iso,
                )
            ],
            overall_confidence=0.99,
        )
        self.save_entity(google, persist=False)

        # 3. Spotify
        spotify = KnowledgeEntity(
            entity_id="company:spotify",
            entity_name="Spotify",
            category=KnowledgeCategory.COMPANY,
            description="Spotify is a proprietary Swedish audio streaming and media services provider founded in 2006 by Daniel Ek and Martin Lorentzon.",
            aliases=["Spotify", "Spotify Technology S.A."],
            facts={
                "founders": FactClaim(
                    attribute="founders",
                    value="Daniel Ek and Martin Lorentzon",
                    confidence=0.99,
                    verification_status=VerificationStatus.VERIFIED,
                    supporting_sources=["Wikipedia"],
                    last_verified_at=now_iso,
                ),
                "founded_year": FactClaim(
                    attribute="founded_year",
                    value="2006",
                    confidence=0.99,
                    verification_status=VerificationStatus.VERIFIED,
                    supporting_sources=["Wikipedia"],
                    last_verified_at=now_iso,
                ),
                "ceo": FactClaim(
                    attribute="ceo",
                    value="Daniel Ek",
                    confidence=0.99,
                    verification_status=VerificationStatus.VERIFIED,
                    supporting_sources=["Wikipedia"],
                    last_verified_at=now_iso,
                ),
                "headquarters": FactClaim(
                    attribute="headquarters",
                    value="Stockholm, Sweden",
                    confidence=0.99,
                    verification_status=VerificationStatus.VERIFIED,
                    supporting_sources=["Wikipedia"],
                    last_verified_at=now_iso,
                ),
            },
            sources=[
                SourceCitation(
                    source_name="Wikipedia (Spotify)",
                    url="https://en.wikipedia.org/wiki/Spotify",
                    tier=SourceReliabilityTier.TIER_1_PRIMARY,
                    retrieved_at=now_iso,
                )
            ],
            overall_confidence=0.99,
        )
        self.save_entity(spotify, persist=False)

        # 4. Reliance Industries
        reliance = KnowledgeEntity(
            entity_id="company:reliance_industries",
            entity_name="Reliance Industries",
            category=KnowledgeCategory.COMPANY,
            description="Reliance Industries Limited is an Indian multinational conglomerate headquartered in Mumbai, India, with diverse businesses in energy, petrochemicals, natural gas, retail, telecommunications (Jio), and digital services.",
            aliases=["Reliance", "Reliance Industries", "RIL", "Reliance Industries Limited"],
            facts={
                "founders": FactClaim(
                    attribute="founders",
                    value="Dhirubhai Ambani",
                    confidence=0.99,
                    verification_status=VerificationStatus.VERIFIED,
                    supporting_sources=["Wikipedia"],
                    last_verified_at=now_iso,
                ),
                "founded_year": FactClaim(
                    attribute="founded_year",
                    value="1958",
                    confidence=0.99,
                    verification_status=VerificationStatus.VERIFIED,
                    supporting_sources=["Wikipedia"],
                    last_verified_at=now_iso,
                ),
                "ceo": FactClaim(
                    attribute="ceo",
                    value="Mukesh Ambani (Chairman & Managing Director)",
                    confidence=0.99,
                    verification_status=VerificationStatus.VERIFIED,
                    supporting_sources=["Wikipedia"],
                    last_verified_at=now_iso,
                ),
                "headquarters": FactClaim(
                    attribute="headquarters",
                    value="Mumbai, Maharashtra, India",
                    confidence=0.99,
                    verification_status=VerificationStatus.VERIFIED,
                    supporting_sources=["Wikipedia"],
                    last_verified_at=now_iso,
                ),
            },
            sources=[
                SourceCitation(
                    source_name="Wikipedia (Reliance Industries)",
                    url="https://en.wikipedia.org/wiki/Reliance_Industries",
                    tier=SourceReliabilityTier.TIER_1_PRIMARY,
                    retrieved_at=now_iso,
                )
            ],
            overall_confidence=0.99,
        )
        self.save_entity(reliance, persist=False)

    def _normalize_key(self, text: str) -> str:
        """Normalizes lookup key by stripping punctuation and corporate suffixes."""
        t = (text or "").lower().strip()
        t = re.sub(r"\b(?:company|corporation|inc|limited|ltd|pvt|co|technologies|solutions)\b", "", t).strip()
        return re.sub(r"[^a-z0-9]+", "", t)

    def get_entity(self, name_or_alias: str) -> Optional[KnowledgeEntity]:
        """Fast lookup by entity name, alias, or slug."""
        if not name_or_alias:
            return None
        norm = self._normalize_key(name_or_alias)

        # 1. Direct alias index lookup
        if norm in self._alias_index:
            ent_id = self._alias_index[norm]
            return self._entities.get(ent_id)

        # 2. Iterate entities check
        for ent in self._entities.values():
            if self._normalize_key(ent.entity_name) == norm:
                return ent
            for alias in ent.aliases:
                if self._normalize_key(alias) == norm:
                    return ent

        # 3. Query Supabase Database Source of Truth
        try:
            from .supabase_store import AloneSupabaseClient
            sb_data = AloneSupabaseClient.lookup_knowledge_entity(name_or_alias)
            if sb_data:
                now_iso = datetime.now(timezone.utc).isoformat()
                facts = {}
                for fk, fv in sb_data.get("facts", {}).items():
                    facts[fk] = FactClaim(
                        attribute=fk,
                        value=fv.get("value", ""),
                        confidence=fv.get("confidence", 0.95),
                        verification_status=VerificationStatus(fv.get("verification_status", "VERIFIED")),
                        supporting_sources=["Supabase Knowledge Base"],
                        last_verified_at=now_iso,
                    )
                cat_str = sb_data.get("category", "company").lower()
                try:
                    cat = KnowledgeCategory(cat_str)
                except ValueError:
                    cat = KnowledgeCategory.COMPANY

                reconstructed = KnowledgeEntity(
                    entity_id=f"{cat.value}:{norm}",
                    entity_name=sb_data.get("canonical_name", name_or_alias.title()),
                    category=cat,
                    description=sb_data.get("description", ""),
                    aliases=[sb_data.get("canonical_name", name_or_alias.title()), name_or_alias],
                    facts=facts,
                    sources=[],
                    verification_status=VerificationStatus.VERIFIED,
                    overall_confidence=sb_data.get("overall_confidence", 0.95),
                    created_at=now_iso,
                    last_verified_at=now_iso,
                )
                self.save_entity(reconstructed, persist=False)
                return reconstructed
        except Exception as e:
            logger.debug(f"Supabase entity lookup error: {e}")

        return None

    def save_entity(self, entity: KnowledgeEntity, persist: bool = True) -> None:
        """Saves or updates a verified entity in the General Knowledge Base."""
        self._entities[entity.entity_id] = entity

        # Index primary name and aliases
        self._alias_index[self._normalize_key(entity.entity_name)] = entity.entity_id
        for alias in entity.aliases:
            self._alias_index[self._normalize_key(alias)] = entity.entity_id

        if persist:
            self._persist_to_disk()
            try:
                from .supabase_store import AloneSupabaseClient
                AloneSupabaseClient.save_knowledge_entity(
                    canonical_name=entity.entity_name,
                    category=entity.category.value,
                    description=entity.description,
                    aliases=entity.aliases,
                    facts=entity.facts,
                    overall_confidence=entity.overall_confidence,
                )
            except Exception as e:
                logger.debug(f"Supabase entity sync error: {e}")

    def has_entity(self, name_or_alias: str) -> bool:
        return self.get_entity(name_or_alias) is not None

    def get_fact(self, entity_name: str, attribute: str) -> Optional[str]:
        ent = self.get_entity(entity_name)
        if not ent or attribute not in ent.facts:
            return None
        return ent.facts[attribute].value

    def _persist_to_disk(self) -> None:
        try:
            data = {k: v.to_dict() for k, v in self._entities.items()}
            with open(self.persistence_path, "w", encoding="utf-8") as f:
                json.dump(data, f, indent=2, ensure_ascii=False)
        except Exception as e:
            logger.debug(f"Failed to persist knowledge store to disk: {e}")

    def _load_from_disk(self) -> None:
        if not os.path.exists(self.persistence_path):
            return
        try:
            with open(self.persistence_path, "r", encoding="utf-8") as f:
                data = json.load(f)
            for ent_id, d in data.items():
                # Reconstruct FactClaims
                facts = {}
                for fk, fv in d.get("facts", {}).items():
                    facts[fk] = FactClaim(
                        attribute=fv.get("attribute", fk),
                        value=fv.get("value", ""),
                        confidence=fv.get("confidence", 0.9),
                        verification_status=VerificationStatus(fv.get("verification_status", "VERIFIED")),
                        supporting_sources=fv.get("supporting_sources", []),
                        last_verified_at=fv.get("last_verified_at"),
                    )
                # Reconstruct Citations
                citations = []
                for sc in d.get("sources", []):
                    tier_str = sc.get("tier", "TIER_1_PRIMARY")
                    try:
                        tier = SourceReliabilityTier(tier_str)
                    except ValueError:
                        tier = SourceReliabilityTier.TIER_1_PRIMARY
                    citations.append(
                        SourceCitation(
                            source_name=sc.get("source_name", "Source"),
                            url=sc.get("url", ""),
                            tier=tier,
                            retrieved_at=sc.get("retrieved_at", ""),
                            snippet=sc.get("snippet", ""),
                        )
                    )
                category_str = d.get("category", "company")
                try:
                    cat = KnowledgeCategory(category_str)
                except ValueError:
                    cat = KnowledgeCategory.COMPANY

                ent = KnowledgeEntity(
                    entity_id=ent_id,
                    entity_name=d.get("entity_name", ""),
                    category=cat,
                    description=d.get("description", ""),
                    aliases=d.get("aliases", []),
                    facts=facts,
                    sources=citations,
                    verification_status=VerificationStatus(d.get("verification_status", "VERIFIED")),
                    overall_confidence=d.get("overall_confidence", 0.95),
                    version=d.get("version", 1),
                    created_at=d.get("created_at", ""),
                    last_verified_at=d.get("last_verified_at", ""),
                )
                self.save_entity(ent, persist=False)
        except Exception as e:
            logger.debug(f"Failed to load knowledge store from disk: {e}")
