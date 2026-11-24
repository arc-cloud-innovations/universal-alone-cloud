"""
ALONE Autonomous Knowledge Acquisition Intelligence (AKAI) - Master Engine.
Cognitive Core: Coordinates Gap Detection -> Multi-Source Research -> Truth Verification -> Structuring -> Memory Persistence.
"""

from __future__ import annotations

import asyncio
import logging
import re
from typing import Any, Dict, List, Optional, Tuple

from .autonomous_research_agent import AutonomousResearchAgent
from .continuous_learning import ContinuousLearningLogger
from .knowledge_gap_detector import KnowledgeGapDetector
from .knowledge_memory import GeneralKnowledgeStore
from .knowledge_structuring import KnowledgeStructuringEngine
from .models import (
    KnowledgeCategory,
    KnowledgeEntity,
    KnowledgeGapAnalysis,
    KnowledgeState,
    SourceCitation,
)
from .truth_verification_engine import TruthVerificationEngine

logger = logging.getLogger("alone.mistral.akai")


class KnowledgeAcquisitionEngine:
    """Master orchestrator for autonomous factual knowledge acquisition and retrieval."""

    @classmethod
    def _format_fact_answer(cls, entity: KnowledgeEntity, attribute: str, is_short: bool = False) -> str:
        """Formats a natural, verified response for a specific requested attribute."""
        fact = entity.facts.get(attribute)
        if not fact:
            return entity.format_editorial_overview()

        val = fact.value
        name = entity.entity_name

        if is_short:
            return val

        if attribute == "founders":
            return f"{val} founded {name}."
        elif attribute == "ceo":
            return f"{val} is the Chief Executive Officer of {name}."
        elif attribute == "headquarters":
            return f"{name} is headquartered in {val}."
        elif attribute == "founded_year":
            return f"{name} was founded in {val}."
        elif attribute == "services":
            return f"{name} provides {val}."

        return f"{name}'s {attribute} is {val}."

    @classmethod
    async def acquire_or_retrieve(
        cls,
        query: str,
        active_entity: Optional[str] = None,
        is_short_requested: bool = False,
    ) -> Optional[Dict[str, Any]]:
        """
        Main entry point for factual knowledge acquisition and retrieval.
        Returns None if the query is not an entity/knowledge query.
        """
        store = GeneralKnowledgeStore.get_instance()
        gap = KnowledgeGapDetector.detect_gap(query, active_entity, store)

        if not gap.target_entity:
            return None

        # Case 1: Knowledge already exists in Layer 3 General Knowledge Base
        if not gap.needs_research:
            entity = store.get_entity(gap.target_entity)
            if entity:
                attr = gap.requested_attribute or "overview"
                if attr == "overview":
                    answer = entity.format_editorial_overview()
                else:
                    answer = cls._format_fact_answer(entity, attr, is_short=is_short_requested)

                return {
                    "answer": answer,
                    "entity": entity,
                    "target_entity": entity.entity_name,
                    "sources": [s.to_dict() for s in entity.sources],
                    "cached": True,
                    "state": KnowledgeState.KNOWN_AND_CURRENT.value,
                    "confidence": entity.overall_confidence,
                }

        # Case 2: Knowledge Gap Detected -> Run Autonomous Multi-Source Research
        logger.info(f"AKAI executing autonomous research for unknown entity: {gap.target_entity}")
        dossier = await AutonomousResearchAgent.research_entity(gap.target_entity, gap.target_category.value)

        if not dossier.get("has_findings"):
            logger.info(f"AKAI found no public records for entity: {gap.target_entity}")
            return None

        # Step 3: Truth Verification & Cross-Source Fact Extraction
        verified_claims = TruthVerificationEngine.verify_and_extract_facts(dossier)

        # Step 4: Canonical Knowledge Structuring
        entity = KnowledgeStructuringEngine.structure_entity(dossier, verified_claims)

        # Step 5: Persist to Layer 3 General Knowledge Base (0ms for future turns)
        store.save_entity(entity, persist=True)

        # Step 6: Synthesize Answer
        attr = gap.requested_attribute or "overview"
        if attr == "overview":
            answer = entity.format_editorial_overview()
        else:
            answer = cls._format_fact_answer(entity, attr, is_short=is_short_requested)

        # Step 7: Continuous Learning Trajectory Logging
        ContinuousLearningLogger.log_trajectory(gap, dossier, entity, answer)

        return {
            "answer": answer,
            "entity": entity,
            "target_entity": entity.entity_name,
            "sources": [s.to_dict() for s in entity.sources],
            "cached": False,
            "state": KnowledgeState.UNKNOWN.value,
            "confidence": entity.overall_confidence,
        }

    @classmethod
    def acquire_or_retrieve_sync(
        cls,
        query: str,
        active_entity: Optional[str] = None,
        is_short_requested: bool = False,
    ) -> Optional[Dict[str, Any]]:
        """Synchronous wrapper for contexts without an active event loop."""
        try:
            loop = asyncio.get_event_loop()
            if loop.is_running():
                # In running loop, run in separate thread
                import concurrent.futures
                with concurrent.futures.ThreadPoolExecutor(max_workers=1) as pool:
                    return pool.submit(
                        asyncio.run,
                        cls.acquire_or_retrieve(query, active_entity, is_short_requested)
                    ).result(timeout=6.0)
            return loop.run_until_complete(cls.acquire_or_retrieve(query, active_entity, is_short_requested))
        except Exception as e:
            logger.debug(f"acquire_or_retrieve_sync error: {e}")
            # Fallback to local store check only
            store = GeneralKnowledgeStore.get_instance()
            target_ent, _, req_attr = KnowledgeGapDetector.extract_target_entity(query, active_entity)
            if target_ent:
                ent = store.get_entity(target_ent)
                if ent:
                    attr = req_attr or "overview"
                    ans = ent.format_editorial_overview() if attr == "overview" else cls._format_fact_answer(ent, attr, is_short_requested)
                    return {
                        "answer": ans,
                        "entity": ent,
                        "target_entity": ent.entity_name,
                        "sources": [s.to_dict() for s in ent.sources],
                        "cached": True,
                        "state": KnowledgeState.KNOWN_AND_CURRENT.value,
                        "confidence": ent.overall_confidence,
                    }
            return None
