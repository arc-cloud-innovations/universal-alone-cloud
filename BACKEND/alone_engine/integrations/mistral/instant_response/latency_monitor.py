"""
ALONE Instant Response Intelligence Engine - Latency Monitor & Performance Telemetry.
Tracks exact millisecond-level lifecycle timestamps across all execution stages:
- request_received_at
- intent_completed_at
- retrieval_completed_at
- first_token_at
- generation_completed_at

Computes:
- intent_ms
- retrieval_ms
- ttft_ms (time to first token)
- generation_ms
- total_latency_ms

Asynchronously logs telemetry into Supabase without blocking the streaming response loop.
"""

import asyncio
import logging
import os
import time
from datetime import datetime, timezone
from typing import Any, Dict, List, Optional
from uuid import uuid4

try:
    import httpx
except ImportError:
    httpx = None

logger = logging.getLogger("alone.performance.latency_monitor")

SUPABASE_URL = os.getenv("SUPABASE_URL", "https://rikhxcqwtnljurvrulyv.supabase.co").strip().rstrip("/")
SUPABASE_SERVICE_ROLE_KEY = os.getenv(
    "SUPABASE_SERVICE_ROLE_KEY",
    "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InJpa2h4Y3F3dG5sanVydnJ1bHl2Iiwicm9sZSI6InNlcnZpY2Vfcm9sZSIsImlhdCI6MTc5MDU1NjkxOCwiZXhwIjoyMTA2MTMyOTE4fQ.2YvdpBBNn3RT7HqGbarGbpw32H7FJ1kEBgg3gFmcmz8",
).strip()


class LatencyProfiler:
    """High-precision per-request latency profiler."""

    def __init__(self, request_id: Optional[str] = None):
        self.request_id = request_id or str(uuid4())
        self.t_start = time.perf_counter()
        self.dt_received = datetime.now(timezone.utc)

        self.t_intent_done: Optional[float] = None
        self.dt_intent_done: Optional[datetime] = None

        self.t_retrieval_done: Optional[float] = None
        self.dt_retrieval_done: Optional[datetime] = None

        self.t_first_token: Optional[float] = None
        self.dt_first_token: Optional[datetime] = None

        self.t_generation_done: Optional[float] = None
        self.dt_generation_done: Optional[datetime] = None

        self.input_tokens: int = 0
        self.output_tokens: int = 0
        self.cache_hit: bool = False

    def mark_intent_done(self) -> float:
        self.t_intent_done = time.perf_counter()
        self.dt_intent_done = datetime.now(timezone.utc)
        return (self.t_intent_done - self.t_start) * 1000.0

    def mark_retrieval_done(self) -> float:
        self.t_retrieval_done = time.perf_counter()
        self.dt_retrieval_done = datetime.now(timezone.utc)
        start = self.t_intent_done or self.t_start
        return (self.t_retrieval_done - start) * 1000.0

    def mark_first_token(self) -> float:
        if self.t_first_token is None:
            self.t_first_token = time.perf_counter()
            self.dt_first_token = datetime.now(timezone.utc)
        return (self.t_first_token - self.t_start) * 1000.0

    def mark_generation_done(self) -> float:
        self.t_generation_done = time.perf_counter()
        self.dt_generation_done = datetime.now(timezone.utc)
        return (self.t_generation_done - self.t_start) * 1000.0

    @property
    def intent_ms(self) -> float:
        if self.t_intent_done is not None:
            return round((self.t_intent_done - self.t_start) * 1000.0, 2)
        return 0.0

    @property
    def retrieval_ms(self) -> float:
        if self.t_retrieval_done is not None:
            base = self.t_intent_done if self.t_intent_done is not None else self.t_start
            return round(max(0.0, (self.t_retrieval_done - base) * 1000.0), 2)
        return 0.0

    @property
    def ttft_ms(self) -> float:
        if self.t_first_token is not None:
            return round((self.t_first_token - self.t_start) * 1000.0, 2)
        return 0.0

    @property
    def generation_ms(self) -> float:
        if self.t_generation_done is not None:
            base = self.t_first_token or self.t_retrieval_done or self.t_intent_done or self.t_start
            return round(max(0.0, (self.t_generation_done - base) * 1000.0), 2)
        return 0.0

    @property
    def total_latency_ms(self) -> float:
        end = self.t_generation_done or time.perf_counter()
        return round((end - self.t_start) * 1000.0, 2)

    def to_dict(self) -> Dict[str, Any]:
        return {
            "request_id": self.request_id,
            "intent_ms": self.intent_ms,
            "retrieval_ms": self.retrieval_ms,
            "ttft_ms": self.ttft_ms,
            "generation_ms": self.generation_ms,
            "total_latency_ms": self.total_latency_ms,
            "input_tokens": self.input_tokens,
            "output_tokens": self.output_tokens,
            "cache_hit": self.cache_hit,
        }

    async def log_telemetry_async(
        self,
        conversation_id: str,
        user_id: Optional[str],
        query: str,
        intent: str,
        routing_path: str,
        chosen_model: Optional[str],
        status: str = "SUCCESS",
        error_message: Optional[str] = None,
        retrieval_type: Optional[str] = None,
        retrieval_count: int = 0,
    ) -> None:
        """Asynchronously inserts metrics into Supabase in background tasks without blocking client."""
        if not SUPABASE_URL or not SUPABASE_SERVICE_ROLE_KEY or httpx is None:
            return

        headers = {
            "apikey": SUPABASE_SERVICE_ROLE_KEY,
            "Authorization": f"Bearer {SUPABASE_SERVICE_ROLE_KEY}",
            "Content-Type": "application/json",
            "Prefer": "return=minimal",
        }

        req_payload = {
            "request_id": self.request_id,
            "conversation_id": conversation_id or "default_session",
            "user_id": user_id or "anonymous",
            "query": query[:500],
            "intent": intent,
            "routing_path": routing_path,
            "chosen_model": chosen_model,
            "request_received_at": self.dt_received.isoformat(),
            "intent_completed_at": self.dt_intent_done.isoformat() if self.dt_intent_done else None,
            "retrieval_completed_at": self.dt_retrieval_done.isoformat() if self.dt_retrieval_done else None,
            "first_token_at": self.dt_first_token.isoformat() if self.dt_first_token else None,
            "generation_completed_at": self.dt_generation_done.isoformat() if self.dt_generation_done else None,
            "total_latency_ms": self.total_latency_ms,
            "ttft_ms": self.ttft_ms,
            "intent_ms": self.intent_ms,
            "retrieval_ms": self.retrieval_ms,
            "generation_ms": self.generation_ms,
            "input_tokens": self.input_tokens,
            "output_tokens": self.output_tokens,
            "cache_hit": self.cache_hit,
        }

        model_payload = None
        if chosen_model:
            model_payload = {
                "request_id": self.request_id,
                "model_name": chosen_model,
                "prompt_tokens": self.input_tokens,
                "completion_tokens": self.output_tokens,
                "ttft_ms": self.ttft_ms,
                "tokens_per_second": (
                    round(self.output_tokens / (self.generation_ms / 1000.0), 2)
                    if (self.output_tokens and self.generation_ms > 0)
                    else 0.0
                ),
                "total_latency_ms": self.total_latency_ms,
                "status": status,
                "error_message": error_message,
            }

        retrieval_payload = None
        if retrieval_type or self.retrieval_ms > 0:
            retrieval_payload = {
                "request_id": self.request_id,
                "retrieval_type": retrieval_type or ("CACHE" if self.cache_hit else "DATABASE"),
                "latency_ms": self.retrieval_ms,
                "results_count": retrieval_count,
                "cache_hit": self.cache_hit,
                "query_text": query[:200],
            }

        async def _insert_records():
            try:
                async with httpx.AsyncClient(timeout=4.0) as client:
                    await client.post(f"{SUPABASE_URL}/rest/v1/request_metrics", headers=headers, json=req_payload)
                    if model_payload:
                        await client.post(f"{SUPABASE_URL}/rest/v1/model_latency_metrics", headers=headers, json=model_payload)
                    if retrieval_payload:
                        await client.post(f"{SUPABASE_URL}/rest/v1/retrieval_latency_metrics", headers=headers, json=retrieval_payload)
            except Exception as e:
                logger.debug(f"Async telemetry logging error: {e}")

        # Fire and forget task
        try:
            loop = asyncio.get_event_loop()
            if loop.is_running():
                loop.create_task(_insert_records())
        except Exception:
            pass
