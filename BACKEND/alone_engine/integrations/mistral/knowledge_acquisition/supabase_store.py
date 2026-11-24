"""
ALONE Supabase Unified Intelligence Database Client.
Connects ALONE Intelligence Engine to Supabase PostgreSQL source of truth:
  - Domain 02: Conversation State & References
  - Domain 04: Memory Intelligence
  - Domain 05: General Knowledge Base (Entities, Aliases, Facts)
  - Domain 06: Retrieval Diagnostics
  - Domain 07: Research Tasks & Evidence
  - Domain 08: Truth Verification
  - Domain 09: Tool Executions
  - Domain 10: Model Runs & Training Trajectories
"""

from __future__ import annotations

import logging
import os
import re
from datetime import datetime, timezone
from typing import Any, Dict, List, Optional

try:
    import httpx
except ImportError:
    httpx = None

logger = logging.getLogger("alone.mistral.supabase_db")

DEFAULT_SUPABASE_URL = "https://rikhxcqwtnljurvrulyv.supabase.co"
DEFAULT_SERVICE_ROLE_KEY = (
    "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9."
    "eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InJpa2h4Y3F3dG5sanVydnJ1bHl2Iiwicm9sZSI6InNlcnZpY2Vfcm9sZSIsImlhdCI6MTc5MDU1NjkxOCwiZXhwIjoyMTA2MTMyOTE4fQ."
    "2YvdpBBNn3RT7HqGbarGbpw32H7FJ1kEBgg3gFmcmz8"
)


class AloneSupabaseClient:
    """Enterprise client for ALONE Unified Intelligence Database in Supabase."""

    @classmethod
    def get_url(cls) -> str:
        return (os.getenv("SUPABASE_URL", "").strip() or DEFAULT_SUPABASE_URL).rstrip("/")

    @classmethod
    def get_service_key(cls) -> str:
        return os.getenv("SUPABASE_SERVICE_ROLE_KEY", "").strip() or DEFAULT_SERVICE_ROLE_KEY

    @classmethod
    def _headers(cls) -> Dict[str, str]:
        key = cls.get_service_key()
        return {
            "apikey": key,
            "Authorization": f"Bearer {key}",
            "Content-Type": "application/json",
            "Prefer": "return=representation",
        }

    # ------------------------------------------------------------------------
    # DOMAIN 05: GENERAL KNOWLEDGE BASE
    # ------------------------------------------------------------------------

    @classmethod
    def lookup_knowledge_entity(cls, lookup_name: str) -> Optional[Dict[str, Any]]:
        """Fast lookup of canonical entity and active facts via database RPC."""
        if not lookup_name or httpx is None:
            return None
        url = f"{cls.get_url()}/rest/v1/rpc/lookup_verified_knowledge_entity"
        try:
            with httpx.Client(timeout=2.0) as client:
                resp = client.post(url, headers=cls._headers(), json={"lookup_name": lookup_name})
                if resp.status_code == 200 and resp.json():
                    return resp.json()
        except Exception as e:
            logger.debug(f"Supabase lookup_knowledge_entity error: {e}")
        return None

    @classmethod
    def save_knowledge_entity(
        cls,
        canonical_name: str,
        category: str,
        description: str,
        aliases: List[str],
        facts: Dict[str, Any],
        overall_confidence: float = 0.95,
    ) -> Optional[str]:
        """Saves a canonical entity, its aliases, and structured facts to Supabase."""
        if httpx is None:
            return None

        url = f"{cls.get_url()}/rest/v1"
        try:
            with httpx.Client(timeout=3.0) as client:
                # 1. Upsert entity
                entity_payload = {
                    "canonical_name": canonical_name,
                    "category": category.upper(),
                    "description": description,
                    "overall_confidence": overall_confidence,
                    "verification_status": "VERIFIED",
                    "last_verified_at": datetime.now(timezone.utc).isoformat(),
                }
                headers = cls._headers()
                headers["Prefer"] = "resolution=merge-duplicates,return=representation"

                resp = client.post(f"{url}/knowledge_entities", headers=headers, json=entity_payload)
                if resp.status_code not in (200, 201):
                    logger.debug(f"Failed to upsert knowledge_entity: {resp.status_code} {resp.text}")
                    return None

                res_json = resp.json()
                entity_id = res_json[0]["id"] if res_json else None
                if not entity_id:
                    return None

                # 2. Upsert aliases
                alias_records = []
                for a in aliases:
                    norm = re.sub(r"[^a-zA-Z0-9]", "", a.lower())
                    if norm:
                        alias_records.append({
                            "entity_id": entity_id,
                            "alias": a,
                            "normalized_alias": norm,
                        })

                if alias_records:
                    headers["Prefer"] = "resolution=ignore-duplicates"
                    client.post(f"{url}/knowledge_entity_aliases", headers=headers, json=alias_records)

                # 3. Upsert facts
                fact_records = []
                for attr, f_data in facts.items():
                    val = f_data.value if hasattr(f_data, "value") else str(f_data)
                    conf = f_data.confidence if hasattr(f_data, "confidence") else 0.95
                    fact_records.append({
                        "entity_id": entity_id,
                        "attribute": attr,
                        "value_text": val,
                        "confidence": conf,
                        "verification_status": "VERIFIED",
                        "last_verified_at": datetime.now(timezone.utc).isoformat(),
                    })

                if fact_records:
                    headers["Prefer"] = "resolution=merge-duplicates"
                    client.post(f"{url}/knowledge_facts", headers=headers, json=fact_records)

                return entity_id
        except Exception as e:
            logger.debug(f"Supabase save_knowledge_entity error: {e}")
            return None

    # ------------------------------------------------------------------------
    # DOMAIN 02: CONVERSATION INTELLIGENCE
    # ------------------------------------------------------------------------

    @classmethod
    def update_conversation_state(
        cls,
        conversation_id: str,
        user_id: str,
        active_entity_name: Optional[str] = None,
        active_topic: Optional[str] = None,
        last_message_id: Optional[str] = None,
        state_json: Optional[Dict[str, Any]] = None,
    ) -> bool:
        """Upserts conversation state singleton."""
        if not conversation_id or httpx is None:
            return False
        url = f"{cls.get_url()}/rest/v1/conversation_state"
        headers = cls._headers()
        headers["Prefer"] = "resolution=merge-duplicates"

        payload = {
            "conversation_id": conversation_id,
            "user_id": user_id or "anonymous",
            "active_entity_name": active_entity_name,
            "active_topic": active_topic,
            "last_message_id": last_message_id,
            "state_json": state_json or {},
            "updated_at": datetime.now(timezone.utc).isoformat(),
        }

        try:
            with httpx.Client(timeout=2.0) as client:
                resp = client.post(url, headers=headers, json=payload)
                return resp.status_code in (200, 201)
        except Exception as e:
            logger.debug(f"Supabase update_conversation_state error: {e}")
            return False

    @classmethod
    def record_conversation_reference(
        cls,
        conversation_id: str,
        user_id: str,
        reference_text: str,
        resolved_entity_name: str,
        confidence: float = 0.95,
    ) -> bool:
        """Logs pronoun/coreference resolution."""
        if not conversation_id or httpx is None:
            return False
        url = f"{cls.get_url()}/rest/v1/conversation_references"
        payload = {
            "conversation_id": conversation_id,
            "user_id": user_id or "anonymous",
            "reference_text": reference_text,
            "resolved_entity_name": resolved_entity_name,
            "confidence": confidence,
            "resolution_type": "COGNITIVE_CORE",
            "created_at": datetime.now(timezone.utc).isoformat(),
        }
        try:
            with httpx.Client(timeout=2.0) as client:
                resp = client.post(url, headers=cls._headers(), json=payload)
                return resp.status_code in (200, 201)
        except Exception as e:
            logger.debug(f"Supabase record_conversation_reference error: {e}")
            return False

    # ------------------------------------------------------------------------
    # DOMAIN 07: RESEARCH & EVIDENCE
    # ------------------------------------------------------------------------

    @classmethod
    def log_research_task(
        cls,
        query: str,
        target_entity: Optional[str],
        category: str,
        authority_score: float,
        findings_summary: str,
        citations: List[Any],
        conversation_id: Optional[str] = None,
        user_id: Optional[str] = None,
    ) -> Optional[str]:
        """Logs research task and source citations to Supabase."""
        if httpx is None:
            return None
        url = f"{cls.get_url()}/rest/v1"
        try:
            with httpx.Client(timeout=3.0) as client:
                task_payload = {
                    "user_id": user_id,
                    "conversation_id": conversation_id,
                    "query": query,
                    "target_entity": target_entity,
                    "category": category.upper(),
                    "status": "COMPLETED",
                    "authority_score": authority_score,
                    "findings_summary": findings_summary[:500] if findings_summary else None,
                    "created_at": datetime.now(timezone.utc).isoformat(),
                    "completed_at": datetime.now(timezone.utc).isoformat(),
                }
                resp = client.post(f"{url}/research_tasks", headers=cls._headers(), json=task_payload)
                if resp.status_code not in (200, 201):
                    return None
                task_id = resp.json()[0]["id"]

                # Log sources
                sources_payload = []
                for c in citations:
                    sources_payload.append({
                        "research_task_id": task_id,
                        "source_name": getattr(c, "source_name", "Source"),
                        "url": getattr(c, "url", ""),
                        "tier": getattr(c, "tier", "TIER_1_PRIMARY") if isinstance(getattr(c, "tier", None), str) else getattr(c.tier, "value", "TIER_1_PRIMARY"),
                        "raw_snippet": getattr(c, "snippet", "")[:500] if getattr(c, "snippet", "") else None,
                        "retrieved_at": getattr(c, "retrieved_at", datetime.now(timezone.utc).isoformat()),
                    })
                if sources_payload:
                    client.post(f"{url}/research_sources", headers=cls._headers(), json=sources_payload)

                return task_id
        except Exception as e:
            logger.debug(f"Supabase log_research_task error: {e}")
            return None

    # ------------------------------------------------------------------------
    # DOMAIN 09 & 10: TOOL EXECUTIONS & MODEL RUNS
    # ------------------------------------------------------------------------

    @classmethod
    def log_tool_execution(
        cls,
        tool_name: str,
        parameters: Dict[str, Any],
        conversation_id: Optional[str] = None,
        user_id: Optional[str] = None,
        status: str = "SUCCESS",
        result: Optional[Any] = None,
        error_message: Optional[str] = None,
        latency_ms: Optional[float] = None,
    ) -> bool:
        """Records tool execution telemetry into public.tool_executions."""
        if httpx is None:
            return False
        url = f"{cls.get_url()}/rest/v1/tool_executions"
        payload = {
            "conversation_id": conversation_id,
            "user_id": user_id or "anonymous",
            "tool_name": tool_name,
            "parameters": parameters or {},
            "status": status,
            "result": result if isinstance(result, (dict, list)) else {"value": str(result)} if result is not None else None,
            "error_message": error_message,
            "latency_ms": latency_ms,
            "created_at": datetime.now(timezone.utc).isoformat(),
        }
        try:
            with httpx.Client(timeout=2.0) as client:
                resp = client.post(url, headers=cls._headers(), json=payload)
                return resp.status_code in (200, 201)
        except Exception as e:
            logger.debug(f"Supabase log_tool_execution error: {e}")
            return False

    @classmethod
    def log_model_run(
        cls,
        conversation_id: str,
        user_id: str,
        model_name: str,
        latency_ms: float,
        intent: Optional[str] = None,
        routing_reason: Optional[str] = None,
        decided_answer: Optional[str] = None,
    ) -> bool:
        """Records model execution telemetry."""
        if httpx is None:
            return False
        url = f"{cls.get_url()}/rest/v1/model_runs"
        payload = {
            "conversation_id": conversation_id,
            "user_id": user_id or "anonymous",
            "model_name": model_name,
            "latency_ms": latency_ms,
            "intent": intent,
            "routing_reason": routing_reason,
            "decided_answer": decided_answer[:400] if decided_answer else None,
            "created_at": datetime.now(timezone.utc).isoformat(),
        }
        try:
            with httpx.Client(timeout=2.0) as client:
                resp = client.post(url, headers=cls._headers(), json=payload)
                return resp.status_code in (200, 201)
        except Exception as e:
            logger.debug(f"Supabase log_model_run error: {e}")
            return False

    @classmethod
    def log_training_trajectory(
        cls,
        query: str,
        target_entity: Optional[str],
        gap_state: str,
        final_answer: str,
        sources_consulted: List[str],
        verified_facts: Dict[str, Any],
        sft_sample: Optional[Dict[str, Any]] = None,
        dpo_pair: Optional[Dict[str, Any]] = None,
    ) -> bool:
        """Persists training trajectory record to Supabase."""
        if httpx is None:
            return False
        url = f"{cls.get_url()}/rest/v1/training_trajectories"
        payload = {
            "query": query,
            "target_entity": target_entity,
            "gap_state": gap_state,
            "final_answer": final_answer,
            "sources_consulted": sources_consulted,
            "verified_facts": verified_facts,
            "sft_sample": sft_sample,
            "dpo_pair": dpo_pair,
            "review_status": "PENDING",
            "created_at": datetime.now(timezone.utc).isoformat(),
        }
        try:
            with httpx.Client(timeout=2.0) as client:
                resp = client.post(url, headers=cls._headers(), json=payload)
                return resp.status_code in (200, 201)
        except Exception as e:
            logger.debug(f"Supabase log_training_trajectory error: {e}")
            return False
