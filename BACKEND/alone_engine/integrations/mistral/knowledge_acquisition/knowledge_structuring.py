"""
ALONE Knowledge Structuring Engine.
AKAI Component: Compiles research dossiers and verified claims into canonical KnowledgeEntity records.
"""

from __future__ import annotations

import logging
import re
from datetime import datetime, timezone
from typing import Any, Dict, List

from .models import (
    FactClaim,
    KnowledgeCategory,
    KnowledgeEntity,
    SourceCitation,
    VerificationStatus,
)

logger = logging.getLogger("alone.mistral.structuring")


class KnowledgeStructuringEngine:
    """Structures verified factual dossiers into canonical knowledge entities."""

    @classmethod
    def structure_entity(
        cls,
        dossier: Dict[str, Any],
        verified_claims: Dict[str, FactClaim],
    ) -> KnowledgeEntity:
        """Transforms research dossier and verified claims into a clean KnowledgeEntity."""
        canonical_name = dossier.get("entity_name") or dossier.get("queried_entity", "Unknown")
        category_str = dossier.get("category", "company")
        try:
            category = KnowledgeCategory(category_str)
        except ValueError:
            category = KnowledgeCategory.COMPANY

        slug = re.sub(r"[^a-z0-9_]+", "_", canonical_name.lower()).strip("_")
        entity_id = f"{category.value}:{slug}"

        # Clean description
        desc_claim = verified_claims.get("description")
        desc = desc_claim.value if desc_claim else dossier.get("combined_evidence", "")[:300].strip()

        # Build alias list
        aliases = [canonical_name, canonical_name.lower()]
        queried = dossier.get("queried_entity", "")
        if queried and queried.lower() not in [a.lower() for a in aliases]:
            aliases.append(queried)
            aliases.append(queried.lower())

        # Common company name normalization
        if "airtel" in canonical_name.lower():
            for a in ["Airtel", "Bharti Airtel", "Bharti Airtel Limited", "Airtel India"]:
                if a not in aliases:
                    aliases.append(a)
        elif "google" in canonical_name.lower():
            for a in ["Google", "Google LLC", "Alphabet", "Alphabet Inc"]:
                if a not in aliases:
                    aliases.append(a)
        elif "reliance" in canonical_name.lower():
            for a in ["Reliance", "Reliance Industries", "RIL", "Jio"]:
                if a not in aliases:
                    aliases.append(a)

        citations: List[SourceCitation] = dossier.get("citations", [])
        authority = dossier.get("authority_score", 0.90)

        now_iso = datetime.now(timezone.utc).isoformat()

        return KnowledgeEntity(
            entity_id=entity_id,
            entity_name=canonical_name,
            category=category,
            description=desc,
            aliases=aliases,
            facts=verified_claims,
            sources=citations,
            verification_status=VerificationStatus.VERIFIED,
            overall_confidence=authority,
            version=1,
            created_at=now_iso,
            last_verified_at=now_iso,
        )
