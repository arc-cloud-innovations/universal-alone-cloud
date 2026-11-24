"""
ALONE Continuous Learning & Model Distillation System.
AKAI Component: Captures factual acquisition trajectories, curates verified Q&A pairs,
and compiles offline datasets for SFT and DPO fine-tuning.
"""

from __future__ import annotations

import json
import logging
import os
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Dict, List, Optional

from .models import KnowledgeEntity, KnowledgeGapAnalysis

logger = logging.getLogger("alone.mistral.continuous_learning")


class ContinuousLearningLogger:
    """Logs knowledge acquisition trajectories and exports training datasets for offline Mistral fine-tuning."""

    _trajectory_path: Optional[str] = None

    @classmethod
    def get_trajectory_path(cls) -> str:
        if cls._trajectory_path:
            return cls._trajectory_path
        # Use workspace or /tmp fallback
        target_dir = Path("datasets")
        try:
            target_dir.mkdir(parents=True, exist_ok=True)
            cls._trajectory_path = str(target_dir / "knowledge_trajectories.jsonl")
        except Exception:
            cls._trajectory_path = "/tmp/alone_knowledge_trajectories.jsonl"
        return cls._trajectory_path

    @classmethod
    def log_trajectory(
        cls,
        gap: KnowledgeGapAnalysis,
        dossier: Dict[str, Any],
        entity: KnowledgeEntity,
        final_answer: str,
    ) -> None:
        """Appends a structured research trajectory record."""
        record = {
            "timestamp": datetime.now(timezone.utc).isoformat(),
            "query": gap.query,
            "target_entity": gap.target_entity,
            "gap_state": gap.state.value,
            "category": gap.target_category.value,
            "requested_attribute": gap.requested_attribute,
            "sources_consulted": [c.source_name for c in entity.sources],
            "verified_facts": {k: v.to_dict() for k, v in entity.facts.items()},
            "authority_score": entity.overall_confidence,
            "final_answer": final_answer,
            "sft_training_sample": {
                "messages": [
                    {"role": "user", "content": gap.query},
                    {"role": "assistant", "content": final_answer},
                ]
            },
            "dpo_preference_pair": {
                "prompt": gap.query,
                "chosen": final_answer,
                "rejected": f"Here is the verified information regarding {gap.target_entity or 'General Conversational Inquiry'}.",
            },
        }

        try:
            path = cls.get_trajectory_path()
            with open(path, "a", encoding="utf-8") as f:
                f.write(json.dumps(record, ensure_ascii=False) + "\n")
        except Exception as e:
            logger.debug(f"Continuous learning log write skipped: {e}")

        # Sync to Supabase Unified Intelligence Database
        try:
            from .supabase_store import AloneSupabaseClient
            AloneSupabaseClient.log_training_trajectory(
                query=gap.query,
                target_entity=gap.target_entity,
                gap_state=gap.state.value,
                final_answer=final_answer,
                sources_consulted=[c.source_name for c in entity.sources],
                verified_facts={k: v.to_dict() for k, v in entity.facts.items()},
                sft_sample=record["sft_training_sample"],
                dpo_pair=record["dpo_preference_pair"],
            )
        except Exception as e:
            logger.debug(f"Supabase training trajectory sync error: {e}")
