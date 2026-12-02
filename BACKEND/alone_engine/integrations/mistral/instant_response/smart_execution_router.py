"""
ALONE Smart Execution Router.
Coordinates 7 dedicated execution paths based on lightweight classification:
1. DIRECT_FAST_PATH (< 100ms) - Greetings, exact facts, cached answers, hardware actions.
2. FAST_MISTRAL_PATH (< 800ms TTFT) - Simple questions, short explanations (Ministral 3B).
3. GENERAL_CONVERSATION_PATH - Context-budgeted multi-turn dialogues (Ministral 8B).
4. RESEARCH_PATH - Real-time 2026 live web search & evidence extraction.
5. DEEP_REASONING_PATH - Complex architectural analysis, math, comparisons.
6. CODING_PATH - Programming, syntax debugging, scripts (Codestral 22B).
7. AGENT_EXECUTION_PATH - Multi-step GitHub & system tool actions.
"""

import asyncio
import logging
import os
import time
from typing import Any, AsyncGenerator, Dict, List, Optional, Tuple

from .context_optimizer import ContextOptimizer
from .fast_intent_classifier import (
    FastClassificationResult,
    FastIntentClassifier,
    FastIntentType,
    FastResponseDepth,
    ExecutionPathType,
)
from .intelligent_cache import IntelligentCache
from .latency_monitor import LatencyProfiler

logger = logging.getLogger("alone.performance.router")


class SmartExecutionRouter:
    """Intelligent Request Router dispatching to optimal execution path."""

    @classmethod
    async def route_and_execute(
        cls,
        query: str,
        user_id: Optional[str] = None,
        session_id: Optional[str] = None,
        conversation_history: Optional[List[Dict[str, str]]] = None,
        screen_context: Optional[str] = None,
        preferred_model: Optional[str] = "auto",
        profiler: Optional[LatencyProfiler] = None,
    ) -> Dict[str, Any]:
        """Executes query on the fastest optimal path with full latency instrumentation."""
        prof = profiler or LatencyProfiler()
        sid = session_id or user_id or "default_session"

        # Step 1: Dialogue Context & Entity Resolution
        active_entity = None
        try:
            from integrations.mistral.cognitive_core.dialogue_context import get_dialogue_state
            d_state = get_dialogue_state(session_id=sid, user_id=user_id)
            if conversation_history:
                d_state.hydrate_from_history(conversation_history)
            active_entity = d_state.active_subject
        except Exception as _de:
            logger.debug(f"Dialogue state resolve: {_de}")

        # Step 2: Ultra-Fast Intent Classification (< 5ms)
        clf: FastClassificationResult = FastIntentClassifier.classify(
            query=query,
            active_entity=active_entity,
            conversation_history=conversation_history,
        )
        prof.mark_intent_done()

        # Step 3: Check DIRECT_FAST_PATH Eligibility (< 100ms)
        # 3a. Greeting
        if clf.intent == FastIntentType.GREETING:
            answer = "Hello! I am ALONE, your AI assistant. How can I help you today?"
            prof.mark_first_token()
            prof.mark_generation_done()
            prof.cache_hit = True
            return cls._build_result(
                query=query,
                answer=answer,
                clf=clf,
                chosen_path=ExecutionPathType.DIRECT_FAST_PATH,
                model_name="Instant Intelligence Fast-Path",
                model_id="fast-path-instant",
                prof=prof,
                action=None,
            )

        # 3b. Device Command
        if clf.intent == FastIntentType.DEVICE_COMMAND:
            action = cls._detect_direct_action(query)
            answer = action.get("spoken_ack", "Executing device command.") if action else "Command processed."
            prof.mark_first_token()
            prof.mark_generation_done()
            return cls._build_result(
                query=query,
                answer=answer,
                clf=clf,
                chosen_path=ExecutionPathType.DIRECT_FAST_PATH,
                model_name="Hardware Direct Controller",
                model_id="hardware-direct",
                prof=prof,
                action=action,
            )

        # 3c. Exact Canonical Fact Lookup (Google CEO, Founders, etc.)
        if clf.entity and clf.attribute:
            # Check Memory Tier-1
            cached_fact = IntelligentCache.get_exact_canonical_fact(clf.entity, clf.attribute)
            if cached_fact:
                prof.mark_retrieval_done()
                prof.mark_first_token()
                prof.mark_generation_done()
                prof.cache_hit = True
                return cls._build_result(
                    query=query,
                    answer=cached_fact,
                    clf=clf,
                    chosen_path=ExecutionPathType.DIRECT_FAST_PATH,
                    model_name="Verified Canonical Knowledge Cache",
                    model_id="canonical-cache",
                    prof=prof,
                    action=None,
                )

            # Check Tier-2 Response Cache
            cache_key = IntelligentCache.normalize_key(clf.entity, clf.attribute)
            cached_val = IntelligentCache.get(cache_key, query=query)
            if cached_val:
                prof.mark_retrieval_done()
                prof.mark_first_token()
                prof.mark_generation_done()
                prof.cache_hit = True
                return cls._build_result(
                    query=query,
                    answer=cached_val,
                    clf=clf,
                    chosen_path=ExecutionPathType.DIRECT_FAST_PATH,
                    model_name="Intelligent Response Cache",
                    model_id="response-cache",
                    prof=prof,
                    action=None,
                )

        # Step 4: Dispatch to Advanced Paths via TrainedMistralBridge
        from integrations.mistral.trained_model_bridge import TrainedMistralBridge, AssistantMistralRequest

        budget = ContextOptimizer.get_budget(clf.execution_path.value)
        pruned_history = ContextOptimizer.prune_conversation_history(
            conversation_history,
            active_entity=clf.entity or active_entity,
            max_turns=3,
        )

        # Forward request to TrainedMistralBridge with optimized context
        req = AssistantMistralRequest(
            query=clf.resolved_query or query,
            user_id=user_id,
            session_id=session_id,
            conversation_history=pruned_history,
            screen_context=screen_context,
            preferred_model=preferred_model,
        )

        bridge_res = await TrainedMistralBridge.generate_response(req)
        prof.mark_first_token()
        prof.mark_generation_done()

        # Update cache if appropriate
        answer_text = bridge_res.get("answer") or bridge_res.get("content") or ""
        if clf.entity and clf.attribute and answer_text and not IntelligentCache.is_time_sensitive(query):
            cache_key = IntelligentCache.normalize_key(clf.entity, clf.attribute)
            IntelligentCache.set(
                cache_key=cache_key,
                value=answer_text,
                entity=clf.entity,
                attribute=clf.attribute,
                query=query,
            )

        bridge_res["routing_path"] = clf.execution_path.value
        bridge_res["classification"] = clf.to_dict()
        bridge_res["latency_metrics"] = prof.to_dict()
        return bridge_res

    @classmethod
    def _detect_direct_action(cls, query: str) -> Optional[Dict[str, Any]]:
        ql = query.lower()
        if "flashlight" in ql or "torch" in ql:
            turn_on = "on" in ql or "enable" in ql or "start" in ql
            return {
                "type": "TOGGLE_FLASHLIGHT",
                "target": "ON" if turn_on else "OFF",
                "payload": {"state": turn_on},
                "spoken_ack": f"Turning flashlight {'on' if turn_on else 'off'}.",
            }
        if "youtube" in ql and "open" in ql:
            return {
                "type": "OPEN_APP",
                "target": "YouTube",
                "payload": {"package": "com.google.android.youtube"},
                "spoken_ack": "Opening YouTube.",
            }
        if "battery" in ql:
            return {
                "type": "BATTERY_INFO",
                "target": "battery",
                "payload": {},
                "spoken_ack": "Checking battery status.",
            }
        if "time" in ql and ("what" in ql or "current" in ql):
            return {
                "type": "TIME_INFO",
                "target": "time",
                "payload": {},
                "spoken_ack": f"The current time is {time.strftime('%I:%M %p')}.",
            }
        return None

    @classmethod
    def _build_result(
        cls,
        query: str,
        answer: str,
        clf: FastClassificationResult,
        chosen_path: ExecutionPathType,
        model_name: str,
        model_id: str,
        prof: LatencyProfiler,
        action: Optional[Dict[str, Any]],
    ) -> Dict[str, Any]:
        return {
            "success": True,
            "query": query,
            "content": answer,
            "answer": answer,
            "intent": clf.intent.value,
            "routing_path": chosen_path.value,
            "model": model_id,
            "model_name": model_name,
            "model_parameters": "0B (Direct Fast Path)" if chosen_path == ExecutionPathType.DIRECT_FAST_PATH else "3.0B",
            "routing_reason": f"Executed via {chosen_path.value} in {prof.total_latency_ms}ms",
            "action": action,
            "tool_calls": [],
            "tool_results": [],
            "rag_hits": 0,
            "web_sources": [],
            "latency_ms": prof.total_latency_ms,
            "latency_metrics": prof.to_dict(),
            "classification": clf.to_dict(),
        }
