"""ALONE Engineering Learning Loop.
Manages the strict separation between:
1. Operational Learning: In-memory/Supabase project indexes, user preferences,
   and cached successful workflows (instant adaptation per user/repo without model weight changes).
2. Model Learning: Redacted, verified, and opted-in trajectories converted into
   training examples for periodic Mistral fine-tuning and evaluation.
"""

from typing import Dict, Any, List, Optional
import time

class OperationalMemory:
    """Tenant-isolated operational memory for fast execution without retraining."""
    _store: Dict[str, Dict[str, Any]] = {}

    @classmethod
    def save_repository_preference(cls, user_id: str, repo: str, key: str, value: Any):
        store_key = f"{user_id}::{repo}"
        if store_key not in cls._store:
            cls._store[store_key] = {"preferences": {}, "last_scanned": None}
        cls._store[store_key]["preferences"][key] = value

    @classmethod
    def get_repository_preferences(cls, user_id: str, repo: str) -> Dict[str, Any]:
        store_key = f"{user_id}::{repo}"
        return cls._store.get(store_key, {}).get("preferences", {})

class ModelLearningPipeline:
    """Sanitizes, redacts, and curates validated trajectories for future model training."""

    @classmethod
    def sanitize_and_curate_trajectory(
        cls,
        task: str,
        repo_context: Dict[str, Any],
        plan: List[str],
        tool_calls: List[Dict[str, Any]],
        verification_passed: bool
    ) -> Optional[Dict[str, Any]]:
        """Strict privacy redaction and verification filter before adding to candidate dataset."""
        if not verification_passed:
            # Only verified successful or systematically recovered trajectories enter model learning
            return None

        # Redact secrets, tokens, and personal credentials
        sanitized_context = {
            "language": repo_context.get("language", "Unknown"),
            "framework": repo_context.get("framework", "Unknown"),
            "architecture_pattern": repo_context.get("architecture_pattern", "Modular")
        }

        # Redact any bearer tokens or private keys in tool arguments
        sanitized_tools = []
        for tc in tool_calls:
            clean_args = {}
            for k, v in tc.get("arguments", {}).items():
                if any(sec in k.lower() for sec in ["token", "secret", "key", "password", "auth"]):
                    clean_args[k] = "[REDACTED]"
                else:
                    clean_args[k] = v
            sanitized_tools.append({
                "tool": tc.get("tool"),
                "arguments": clean_args
            })

        return {
            "task": task,
            "repository_context": sanitized_context,
            "execution_plan": plan,
            "tool_calls": sanitized_tools,
            "verification": {"tests_passed": True, "evidence_valid": True},
            "timestamp": time.time()
        }

