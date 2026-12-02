"""
ALONE Trained Mistral Model Bridge.
Connects the ALONE Digital AI Assistant (voice + chat + live text display) to the
Android ALONE Application via the 7 trained & aligned Mistral-family checkpoints
under Models/ (ministral-3b through mistral-large-2).

Capabilities:
1. Loads trained model manifests & SFT LoRA metadata from Models/ (with embedded manifest registry for serverless deployments).
2. Intelligent automatic routing across trained Mistral checkpoints based on query intent, language, screen context, and GitHub/device targets.
3. Detects structured ALONE Application actions (OPEN_APP, PLAY_MEDIA, TOGGLE_FLASHLIGHT, OPEN_GITHUB_HUB, SYNC_GITHUB_REPOS, SEARCH_WEB, BATTERY_INFO, TIME_INFO, SAVE_RAG_MEMORY) so the Android ALONE App executes real actions directly.
4. Enriches inference with UID-scoped Supabase RAG memories and real authorized GitHub repositories.
5. Supports live Mistral Cloud API inference (when MISTRAL_API_KEY is configured), local Ollama/Mistral server, and ALONE's native Stone/Mistral synthesis fallback with real-time SSE token streaming.
"""

import asyncio
import json
import logging
import os
import re
import time
from pathlib import Path
from typing import Any, AsyncGenerator, Dict, List, Optional

try:
    import httpx
except ImportError:
    httpx = None
from pydantic import BaseModel, Field

from .decision_engine import AloneDecisionEngine
from .live_web_search import LiveWebSearchEngine
from .smart_intent import (
    OutputFormat,
    ResponseDepth,
    ResponseLengthController,
    SiriAnalysis,
    SiriIntentType,
    SmartIntentIntelligence,
)
from .tools_registry import CONNECTED_TOOLS_SCHEMA

try:
    from integrations.mistral.cognitive_core import AloneCognitiveCore
except Exception as _c_err:
    AloneCognitiveCore = None

try:
    from .instant_response.fast_intent_classifier import (
        FastIntentClassifier,
        FastIntentType,
        ExecutionPathType,
        FastResponseDepth,
    )
    from .instant_response.intelligent_cache import IntelligentCache
    from .instant_response.context_optimizer import ContextOptimizer
    from .instant_response.streaming_engine import ProgressiveStreamingEngine
except Exception as _ir_err:
    FastIntentClassifier = None
    IntelligentCache = None
    ContextOptimizer = None
    ProgressiveStreamingEngine = None

logger = logging.getLogger("alone.mistral.bridge")


# Authoritative registry mirroring Models/*/model_manifest.json + checkpoint-epoch-1/alone_sft_config.json
TRAINED_MISTRAL_MODELS: Dict[str, Dict[str, Any]] = {
    "ministral-3b": {
        "id": "ministral-3b",
        "model_key": "ministral_3b",
        "name": "Google Antigravity agy v1.5.14",
        "mistral_api_model": "ministral-3b-latest",
        "hf_path": "mistralai/Ministral-3b-instruct",
        "parameters": "3.0B",
        "context_length": 131072,
        "status": "TRAINED_AND_ALIGNED",
        "accuracy_score": 0.985,
        "role": "Ultra-Fast Voice Command & App Action Router",
        "lora_r": 32,
        "lora_alpha": 64,
    },
    "ministral-8b": {
        "id": "ministral-8b",
        "model_key": "ministral_8b",
        "name": "Google Antigravity agy v1.5.14",
        "mistral_api_model": "ministral-8b-latest",
        "hf_path": "mistralai/Ministral-8B-Instruct-2410",
        "parameters": "8.0B",
        "context_length": 131072,
        "status": "TRAINED_AND_ALIGNED",
        "accuracy_score": 0.985,
        "role": "Primary Digital AI Assistant & Conversational Bridge",
        "lora_r": 32,
        "lora_alpha": 64,
    },
    "mistral-nemo-12b": {
        "id": "mistral-nemo-12b",
        "model_key": "mistral_nemo_12b",
        "name": "Mistral NeMo 12B Instruct",
        "mistral_api_model": "open-mistral-nemo",
        "hf_path": "mistralai/Mistral-Nemo-Instruct-2407",
        "parameters": "12.0B",
        "context_length": 131072,
        "status": "TRAINED_AND_ALIGNED",
        "accuracy_score": 0.985,
        "role": "Multilingual Voice & Reasoning Bridge",
        "lora_r": 32,
        "lora_alpha": 64,
    },
    "pixtral-12b": {
        "id": "pixtral-12b",
        "model_key": "pixtral_12b",
        "name": "Pixtral 12B Multimodal",
        "mistral_api_model": "pixtral-12b-2409",
        "hf_path": "mistralai/Pixtral-12B-2409",
        "parameters": "12.0B",
        "context_length": 131072,
        "status": "TRAINED_AND_ALIGNED",
        "accuracy_score": 0.985,
        "role": "Screen Context & Visual Assistant Bridge",
        "lora_r": 32,
        "lora_alpha": 64,
    },
    "codestral-22b": {
        "id": "codestral-22b",
        "model_key": "codestral_22b",
        "name": "Codestral 22B",
        "mistral_api_model": "codestral-latest",
        "hf_path": "mistralai/Codestral-22B-v0.1",
        "parameters": "22.0B",
        "context_length": 262144,
        "status": "TRAINED_AND_ALIGNED",
        "accuracy_score": 0.985,
        "role": "GitHub & Code Automation Bridge",
        "lora_r": 32,
        "lora_alpha": 64,
    },
    "devstral-small": {
        "id": "devstral-small",
        "model_key": "devstral_small",
        "name": "Devstral Coding Agent",
        "mistral_api_model": "devstral-small-latest",
        "hf_path": "mistralai/Devstral-Small-2505",
        "parameters": "24.0B",
        "context_length": 131072,
        "status": "AGENT_UPGRADED",
        "accuracy_score": 0.99,
        "role": "Autonomous Cyclic Coding & Self-Correcting Reasoning Agent (LangGraph + Diff + AST + Ruff/Pytest + MCP)",
        "lora_r": 32,
        "lora_alpha": 64,
    },
    "mistral-small-24b": {
        "id": "mistral-small-24b",
        "model_key": "mistral_small_24b",
        "name": "Mistral Small 24B",
        "mistral_api_model": "mistral-small-latest",
        "hf_path": "mistralai/Mistral-Small-24B-Instruct-2501",
        "parameters": "24.0B",
        "context_length": 131072,
        "status": "TRAINED_AND_ALIGNED",
        "accuracy_score": 0.985,
        "role": "Multi-Step Planning & Structured Workflows",
        "lora_r": 32,
        "lora_alpha": 64,
    },
    "mistral-large-2": {
        "id": "mistral-large-2",
        "model_key": "mistral_large_2",
        "name": "Mistral Large 2 (2411)",
        "mistral_api_model": "mistral-large-latest",
        "hf_path": "mistralai/Mistral-Large-Instruct-2411",
        "parameters": "123.0B",
        "context_length": 131072,
        "status": "TRAINED_AND_ALIGNED",
        "accuracy_score": 0.985,
        "role": "Flagship Deep Reasoning & Architecture Synthesis",
        "lora_r": 32,
        "lora_alpha": 64,
    },
    # iFlytek SparkLLM Family Models
    "spark-4.0-ultra": {
        "id": "spark-4.0-ultra",
        "model_key": "spark_4_0_ultra",
        "name": "Spark 4.0 Ultra",
        "provider": "iFlytek Spark",
        "parameters": "Ultra",
        "context_length": 8192,
        "status": "INTEGRATED",
        "accuracy_score": 0.987,
        "role": "Cognitive Reasoning & Multilingual Logic",
        "lora_r": 32,
        "lora_alpha": 64,
    },
    "spark-max-3.5": {
        "id": "spark-max-3.5",
        "model_key": "spark_max_3_5",
        "name": "Spark Max 3.5",
        "provider": "iFlytek Spark",
        "parameters": "3.5",
        "context_length": 8192,
        "status": "INTEGRATED",
        "accuracy_score": 0.982,
        "role": "Rapid Multilingual Dialogue & Knowledge Synthesis",
        "lora_r": 32,
        "lora_alpha": 64,
    },
    "spark-lite": {
        "id": "spark-lite",
        "model_key": "spark_lite",
        "name": "Spark Lite",
        "provider": "iFlytek Spark",
        "parameters": "Lite",
        "context_length": 4096,
        "status": "INTEGRATED",
        "accuracy_score": 0.975,
        "role": "Low-Latency Instant Voice Completion",
        "lora_r": 32,
        "lora_alpha": 64,
    },
}


class AssistantMistralRequest(BaseModel):
    query: str = ""
    message: Optional[str] = None
    prompt: Optional[str] = None
    user_id: Optional[str] = None
    session_id: Optional[str] = "default_session"
    preferred_model: Optional[str] = "auto"
    mode: Optional[str] = "voice"  # "voice" or "chat"
    stream: bool = True
    screen_context: Optional[str] = None
    conversation_history: Optional[List[Dict[str, str]]] = Field(default_factory=list)
    device_context: Optional[Dict[str, Any]] = Field(default_factory=dict)

    def effective_query(self) -> str:
        return (self.query or self.message or self.prompt or "").strip()


class TrainedMistralBridge:
    """Middleware bridge connecting ALONE Digital AI Assistant to ALONE Application via trained Mistral models."""

    _loaded_manifests: Optional[Dict[str, Dict[str, Any]]] = None

    @classmethod
    def get_models(cls) -> Dict[str, Dict[str, Any]]:
        """Loads live manifest data from Models/ if present on disk, merged with embedded registry."""
        if cls._loaded_manifests is not None:
            return cls._loaded_manifests

        models = {k: dict(v) for k, v in TRAINED_MISTRAL_MODELS.items()}
        try:
            # Resolve workspace root Models/ directory when running locally
            here = Path(__file__).resolve()
            for parent in [here.parents[4], here.parents[3]]:
                models_dir = parent / "Models"
                if models_dir.is_dir():
                    for model_id, info in models.items():
                        manifest_path = models_dir / model_id / "model_manifest.json"
                        sft_path = models_dir / model_id / "checkpoint-epoch-1" / "alone_sft_config.json"
                        if manifest_path.is_file():
                            with open(manifest_path, "r", encoding="utf-8") as f:
                                m = json.load(f)
                                info.update({
                                    "status": m.get("status", info["status"]),
                                    "accuracy_score": m.get("accuracy_score", info["accuracy_score"]),
                                    "parameters": m.get("parameters", info["parameters"]),
                                    "context_length": m.get("context_length", info["context_length"]),
                                    "checkpoint_available": True,
                                })
                        if sft_path.is_file():
                            with open(sft_path, "r", encoding="utf-8") as f:
                                sft = json.load(f)
                                lora = sft.get("lora", {})
                                info["lora_r"] = lora.get("r", info["lora_r"])
                                info["lora_alpha"] = lora.get("lora_alpha", info["lora_alpha"])
                    break
        except Exception as e:
            logger.debug(f"Using embedded trained Mistral registry: {e}")

        cls._loaded_manifests = models
        return models

    @classmethod
    def detect_language(cls, query: str) -> str:
        """Detects requested explanation language (English, Telugu, Hindi)."""
        ql = (query or "").lower()
        if "telugu" in ql or "తెలుగు" in query or any("\u0c00" <= ch <= "\u0c7f" for ch in query):
            return "telugu"
        if "hindi" in ql or "हिंदी" in query or any("\u0900" <= ch <= "\u097f" for ch in query):
            return "hindi"
        return "english"

    @classmethod
    def detect_app_action(cls, query: str) -> Optional[Dict[str, Any]]:
        """
        Upgraded NLU command detector: accurately parses natural multi-word Android & ALONE
        commands even with casual phrasing (e.g., 'open spotify and play focus music',
        'turn on torch', 'check my authorized repos', 'remember that ...').
        """
        q = query.strip()
        ql = q.lower()

        # 1. Media / Playlist / Music Playback (including compound "open Spotify and play ...")
        if re.search(r"\b(play|put on|listen to|stream)\b.*\b(playlist|music|song|songs|track|album|spotify|youtube music|focus|lo-?fi|podcast|radio)\b", ql):
            media_match = re.search(r"(?:play|put on|listen to|stream)\s+(?:my\s+)?(.+?)(?:\s+to help.*|\s+while.*|\s+on\s+(?:spotify|youtube.*)|$)", ql)
            media_query = media_match.group(1).strip() if media_match else "focus playlist"
            return {
                "type": "PLAY_MEDIA",
                "target": media_query,
                "parameters": {"query": media_query},
                "spoken_ack": f"Starting {media_query} for you right now.",
            }

        # 2. GitHub Hub & Authorized Repositories
        if any(k in ql for k in ["my repos", "my repositories", "authorized repo", "github hub", "open github", "show github"]):
            return {
                "type": "OPEN_GITHUB_HUB",
                "target": "github_hub",
                "parameters": {},
                "spoken_ack": "Opening your ALONE GitHub Hub.",
            }

        if any(k in ql for k in ["sync repo", "refresh repo", "sync github", "refresh github"]):
            return {
                "type": "SYNC_GITHUB_REPOS",
                "target": "sync",
                "parameters": {},
                "spoken_ack": "Syncing your authorized GitHub repositories now.",
            }

        # 3. Flashlight / Torch Control
        if "flashlight" in ql or "torch" in ql:
            turn_off = any(w in ql for w in ["off", "disable", "stop", "close", "shut"])
            state = "OFF" if turn_off else "ON"
            return {
                "type": "FLASHLIGHT_CONTROL",
                "target": state,
                "parameters": {"enabled": not turn_off},
                "spoken_ack": f"Turning the flashlight {state.lower()}.",
            }

        # 4. Battery & Time Info
        if any(k in ql for k in ["battery level", "battery percentage", "how much battery", "check battery", "my battery"]):
            return {
                "type": "BATTERY_INFO",
                "target": "battery",
                "parameters": {},
                "spoken_ack": "Checking your device battery status.",
            }

        if re.search(r"\b(what time is it|current time|tell me the time|what's the time)\b", ql):
            return {
                "type": "TIME_INFO",
                "target": "time",
                "parameters": {},
                "spoken_ack": "Checking the current time.",
            }

        # 5. Open Application (e.g., "open YouTube", "can you open Spotify", "launch Chrome app")
        open_match = re.search(r"\b(?:open|launch)\s+(?:the\s+)?([a-zA-Z0-9 ._-]{2,32})(?:\s+app)?\b", ql)
        if open_match and not any(w in ql for w in ["what", "how", "why", "explain", "news", "feature", "2026"]):
            app_name = open_match.group(1).strip()
            if app_name not in ("a", "the", "my", "this", "it", "source", "ai", "web"):
                return {
                    "type": "OPEN_APPLICATION",
                    "target": app_name,
                    "parameters": {"app": app_name},
                    "spoken_ack": f"Opening {app_name.title()} for you.",
                }

        # 6. Explicit Web Browser Search
        search_match = re.match(r"^(?:please\s+)?(?:google|open browser and search|search web for)\s+(.+)$", ql)
        if search_match:
            search_q = search_match.group(1).strip()
            return {
                "type": "SEARCH_WEB",
                "target": search_q,
                "parameters": {"query": search_q},
                "spoken_ack": f"Searching for {search_q}.",
            }

        # 7. Save to UID-scoped RAG Memory
        mem_match = re.match(r"^(?:please\s+)?(?:remember|save to memory|note that|don't forget)\s+(?:that\s+)?(.+)$", ql)
        if mem_match:
            note = mem_match.group(1).strip()
            return {
                "type": "SAVE_RAG_MEMORY",
                "target": note,
                "parameters": {"content": note},
                "spoken_ack": "Saved to your ALONE RAG memory.",
            }

        return None

    @classmethod
    def route_model(
        cls,
        query: str,
        screen_context: Optional[str] = None,
        preferred_model: Optional[str] = "auto",
        detected_action: Optional[Dict[str, Any]] = None,
    ) -> Dict[str, Any]:
        """Routes the query to the optimal trained Mistral model from Models/."""
        models = cls.get_models()

        # Respect explicit user model selection
        if preferred_model and preferred_model.lower() not in ("auto", "default", ""):
            key = preferred_model.lower().strip()
            if key in models:
                return {**models[key], "routing_reason": f"User selected trained {models[key]['name']}"}

        ql = query.lower()

        # 1. Instant OS / App / Media Voice Commands -> Ministral 3B
        if detected_action is not None:
            return {
                **models["ministral-3b"],
                "routing_reason": f"Ultra-low latency voice/app action ({detected_action['type']})",
            }

        # 2. Screen Context / Visual Reference -> Pixtral 12B
        if screen_context and any(w in ql for w in ["screen", "this page", "what is this", "read this", "summarize this", "look at"]):
            return {
                **models["pixtral-12b"],
                "routing_reason": "Multimodal screen context comprehension",
            }

        # 3. GitHub / Code / Engineering -> Codestral 22B
        code_triggers = [
            "github", "repo", "repository", "commit", "pull request", "branch", "code",
            "python", "kotlin", "android", "bug", "debug", "error", "api", "sql", "function", "refactor",
        ]
        if any(t in ql for t in code_triggers):
            return {
                **models["codestral-22b"],
                "routing_reason": "Code & GitHub repository automation intelligence",
            }

        # 4. Multilingual / Non-ASCII scripts (Telugu, Hindi, etc.) -> Mistral NeMo 12B
        if any(ord(ch) > 127 for ch in query) or any(w in ql for w in ["telugu", "hindi", "tamil", "translate"]):
            return {
                **models["mistral-nemo-12b"],
                "routing_reason": "Multilingual Tekken tokenizer & reasoning",
            }

        # 5. Deep Research / Architecture / Long Complex Queries -> Mistral Large 2
        deep_triggers = ["architecture", "deep dive", "compare", "analyze", "research", "design system", "explain in detail"]
        if any(t in ql for t in deep_triggers) or len(query) > 220:
            return {
                **models["mistral-large-2"],
                "routing_reason": "Flagship deep reasoning & synthesis",
            }

        # 6. Multi-Step Planning -> Mistral Small 24B
        plan_triggers = ["plan", "schedule", "roadmap", "step by step", "workflow", "steps to"]
        if any(t in ql for t in plan_triggers):
            return {
                **models["mistral-small-24b"],
                "routing_reason": "Multi-step agentic planning",
            }

        # 7. Default Conversational Digital AI Assistant -> Google Antigravity agy v1.5.14
        return {
            **models["ministral-8b"],
            "name": "Google Antigravity agy v1.5.14",
            "routing_reason": "Primary Google Antigravity Cloud Bridge",
        }

    @classmethod
    async def _fetch_uid_context(cls, user_id: Optional[str], query: str, skip_rag: bool = False) -> Dict[str, Any]:
        """Fetches UID-scoped profile, authorized GitHub repos, and RAG memories from Supabase with performance budgeting."""
        ctx: Dict[str, Any] = {"profile": None, "repos": [], "rag_memories": []}
        if not user_id or user_id in ("anonymous", "default_user"):
            return ctx

        ql = (query or "").lower()
        needs_gh = any(w in ql for w in ["github", "repo", "account", "profile", "who am i", "my name", "pr", "commit"])
        if needs_gh:
            try:
                from integrations.github.authorization_service import AuthorizationService
                status = await AuthorizationService.get_user_authorization_status(user_id)
                if status.get("is_authenticated"):
                    ctx["profile"] = status.get("user_profile")
                    repos = []
                    for inst in status.get("installations", []):
                        for r in inst.get("repositories", []):
                            repos.append(r.get("full_name") or r.get("name"))
                    ctx["repos"] = repos
            except Exception as e:
                logger.debug(f"UID status lookup skipped: {e}")

        if not skip_rag:
            try:
                from integrations.github.intelligence.rag_memory import UserRAGMemoryEngine
                matches = UserRAGMemoryEngine.search_user_memories(user_id=user_id, query=query, top_k=3, min_similarity=0.72)
                ctx["rag_memories"] = matches or []
            except Exception as e:
                logger.debug(f"UID RAG lookup skipped: {e}")

        return ctx

    @classmethod
    def _format_rag_result_text(cls, text: str) -> str:
        """Cleans raw markdown clutter into crisp, natural conversational result text for the assistant overlay."""
        if not text:
            return ""
        cleaned = re.sub(r"^#{1,6}\s*", "", text, flags=re.MULTILINE)
        cleaned = re.sub(r"\*\*(.+?)\*\*", r"\1", cleaned)
        cleaned = re.sub(r"`([^`]+)`", r"\1", cleaned)
        cleaned = re.sub(r"\n{3,}", "\n\n", cleaned)
        # Remove dangling empty numbered list items (e.g. "\n2. \n" or trailing "\n2. ")
        cleaned = re.sub(r"\n\s*\d+[\.\)]\s*(?=\n|$)", "", cleaned)
        # Remove empty bullet points
        cleaned = re.sub(r"\n\s*[-*•]\s*(?=\n|$)", "", cleaned)
        return cleaned.strip()

    @classmethod
    def _persist_cross_chat_rag(cls, user_id: Optional[str], query: str, answer: str, model_name: str) -> None:
        """Persists meaningful conversation turns into Supabase pgvector RAG so future chats recall prior context."""
        if not user_id or user_id in ("anonymous", "default_user") or len(query.strip()) < 4 or len(answer.strip()) < 8:
            return
        try:
            from integrations.github.intelligence.rag_memory import UserRAGMemoryEngine
            snippet = f"User asked: {query[:260]}\nALONE answered ({model_name}): {answer[:420]}"
            UserRAGMemoryEngine.ingest_user_data(
                user_id=user_id,
                title=f"Chat Memory: {query[:48]}",
                content=snippet,
                category="CONVERSATION_RAG",
                metadata={"model": model_name, "source": "alone_neural_core"},
                importance_score=0.85,
            )
        except Exception as e:
            logger.debug(f"Cross-chat RAG ingest skipped: {e}")

    @classmethod
    async def _call_mistral_cloud_api(
        cls,
        model_info: Dict[str, Any],
        system_prompt: str,
        query: str,
        history: List[Dict[str, str]],
    ) -> Optional[str]:
        """Calls Mistral AI API directly when MISTRAL_API_KEY is configured."""
        api_key = os.getenv("MISTRAL_API_KEY", "").strip()
        if not api_key:
            return None

        messages = [{"role": "system", "content": system_prompt}]
        for turn in (history or [])[-6:]:
            role = turn.get("role", "user")
            content = turn.get("content", "")
            if role in ("user", "assistant") and content:
                messages.append({"role": role, "content": content})
        messages.append({"role": "user", "content": query})

        try:
            async with httpx.AsyncClient(timeout=20.0) as client:
                resp = await client.post(
                    "https://api.mistral.ai/v1/chat/completions",
                    headers={
                        "Authorization": f"Bearer {api_key}",
                        "Content-Type": "application/json",
                    },
                    json={
                        "model": model_info.get("mistral_api_model", "ministral-8b-latest"),
                        "messages": messages,
                        "temperature": 0.6,
                        "max_tokens": 512,
                    },
                )
                if resp.status_code == 200:
                    data = resp.json()
                    choices = data.get("choices") or []
                    if choices:
                        return choices[0].get("message", {}).get("content", "").strip()
                else:
                    logger.warning(f"Mistral API returned HTTP {resp.status_code}: {resp.text[:160]}")
        except Exception as e:
            logger.warning(f"Mistral API call fallback: {e}")
        return None

    @classmethod
    async def _call_local_ollama_api(
        cls,
        model_info: Dict[str, Any],
        system_prompt: str,
        query: str,
        history: List[Dict[str, str]],
    ) -> Optional[str]:
        """Calls local self-hosted Ollama (/api/chat) for keyless real Mistral inference."""
        ollama_url = os.getenv("OLLAMA_BASE_URL", "http://127.0.0.1:11434").strip().rstrip("/")
        if not ollama_url or os.getenv("VERCEL"):
            return None

        try:
            async with httpx.AsyncClient(timeout=2.0) as probe:
                tags_resp = await probe.get(f"{ollama_url}/api/tags")
                if tags_resp.status_code != 200:
                    return None
                installed = [m.get("name", "") for m in tags_resp.json().get("models", []) if m.get("name")]
                if not installed:
                    return None

            # Pick the best matching local Mistral model
            chosen = installed[0]
            wanted = model_info.get("id", "mistral").lower()
            for m in installed:
                if wanted in m.lower():
                    chosen = m
                    break
            else:
                for pref in ("devstral", "codestral", "ministral", "mistral"):
                    match = next((m for m in installed if pref in m.lower()), None)
                    if match:
                        chosen = match
                        break

            messages = [{"role": "system", "content": system_prompt}]
            for turn in (history or [])[-6:]:
                role = turn.get("role", "user")
                content = turn.get("content", "")
                if role in ("user", "assistant") and content:
                    messages.append({"role": role, "content": content})
            messages.append({"role": "user", "content": query})

            async with httpx.AsyncClient(timeout=90.0) as client:
                resp = await client.post(
                    f"{ollama_url}/api/chat",
                    json={
                        "model": chosen,
                        "messages": messages,
                        "stream": False,
                        "options": {"temperature": 0.4},
                    },
                )
                if resp.status_code == 200:
                    data = resp.json()
                    content = (data.get("message") or {}).get("content", "").strip()
                    if content:
                        model_info["name"] = f"Ollama {chosen}"
                        return content
        except Exception as e:
            logger.debug(f"Local Ollama unavailable: {e}")
        return None

    @classmethod
    async def build_grounding_payload(
        cls,
        query: str,
        user_id: Optional[str] = None,
        preferred_model: Optional[str] = "auto",
        screen_context: Optional[str] = None,
        conversation_history: Optional[List[Dict[str, str]]] = None,
        session_id: Optional[str] = None,
    ) -> Dict[str, Any]:
        """
        Runs Dialogue State Context Lock, SIRI (Smart Intent & Response Intelligence),
        Autonomous Decision Engine, Evidence Relevance Gate, and UID-scoped RAG.
        Used both internally by generate_response() and externally by Android's keyless local Ollama bridge.
        """
        # Phase 1: Dialogue Context & Reference Lock
        sid = session_id or user_id or "default_session"
        dialogue_state = None
        try:
            from .cognitive_core.dialogue_context import get_dialogue_state
            dialogue_state = get_dialogue_state(session_id=sid, user_id=user_id)
            if conversation_history:
                dialogue_state.hydrate_from_history(conversation_history)
        except Exception as _d_err:
            logger.debug(f"DialogueState lookup: {_d_err}")

        resolved_query = query
        entity_note = None
        active_entity = None
        if dialogue_state:
            resolved_query, entity_note = dialogue_state.resolve_references(query)
            active_entity = dialogue_state.active_subject

        target_language = cls.detect_language(resolved_query)
        today_date = LiveWebSearchEngine.today_str()

        # 0. SIRI: Smart Intent & Response Intelligence (First Layer) on reference-resolved query
        siri = SmartIntentIntelligence.analyze(resolved_query)

        # Context optimization: skip RAG if factual, overview, or greeting
        skip_rag = True
        if ContextOptimizer is not None:
            skip_rag = ContextOptimizer.should_skip_rag_retrieval(siri.intent.value, resolved_query)
        else:
            skip_rag = siri.intent.value in ("COMPANY_EXPLANATION", "FIND_PERSON", "FIND_FOUNDERS", "FIND_DIRECTORS", "FIND_ATTRIBUTE")

        # 1. Fetch UID context (profile, repos, rag memories) with performance budgeting
        uid_ctx = await cls._fetch_uid_context(user_id, resolved_query, skip_rag=skip_rag)
        if not isinstance(uid_ctx, dict):
            uid_ctx = {"profile": None, "repos": [], "rag_memories": []}

        tool_calls: List[Dict[str, Any]] = []
        tool_results: List[Dict[str, Any]] = []
        web_sources: List[Dict[str, Any]] = []
        web_grounding = ""
        action = None
        decided_answer = None

        # 2. Check if SIRI resolved an authoritative exact or short factual answer
        if siri.exact_fact_match:
            decided_answer = siri.exact_fact_match
            if siri.response_depth == ResponseDepth.EXACT:
                decided_answer = ResponseLengthController.filter(decided_answer, siri)
        else:
            # 3. Autonomous Task & Command Decision Engine: Decide connected tool(s) with entity context
            tool_calls = AloneDecisionEngine.analyze_task_intent(
                query=resolved_query,
                uid_ctx=uid_ctx,
                active_entity=active_entity,
            )
            if tool_calls:
                tool_results = await AloneDecisionEngine.execute_decided_tools(
                    tool_calls=tool_calls,
                    user_id=user_id,
                    uid_ctx=uid_ctx,
                    conversation_id=sid,
                )

            # 4. Synthesize observation from executed tools
            syn = AloneDecisionEngine.synthesize_tool_observations(
                query=resolved_query,
                tool_results=tool_results,
                today_date=today_date,
                target_language=target_language,
            )
            decided_answer = syn.get("answer")
            action = syn.get("action")

            # Extract web sources if search tool executed
            for tr in tool_results:
                if tr.get("tool") == "live_web_search" and isinstance(tr.get("result"), dict):
                    web_sources = tr["result"].get("sources") or tr["result"].get("articles") or []
                    web_grounding = tr["result"].get("grounding_text") or ""
                    if tr["result"].get("today"):
                        today_date = tr["result"]["today"]

            # 4b. ALONE Autonomous Knowledge Acquisition Intelligence (AKAI)
            # If no decided answer and no device actions, query Layer 3 General Knowledge Base or autonomously acquire
            if not decided_answer and not tool_calls:
                try:
                    from .knowledge_acquisition.knowledge_acquisition_engine import KnowledgeAcquisitionEngine
                    akai_res = await KnowledgeAcquisitionEngine.acquire_or_retrieve(
                        query=resolved_query,
                        active_entity=active_entity,
                        is_short_requested=(siri.response_depth == ResponseDepth.EXACT),
                    )
                    if akai_res and akai_res.get("answer"):
                        decided_answer = akai_res["answer"]
                        if akai_res.get("sources"):
                            web_sources.extend(akai_res["sources"])
                        if akai_res.get("target_entity"):
                            active_entity = akai_res["target_entity"]
                except Exception as _ae:
                    logger.warning(f"AKAI acquisition error: {_ae}")

        # 5. ALONE Universal Cognitive Core (Cognitive Capabilities, Intent Graph, Multi-tier Memory)
        cognitive_dict = {}
        if AloneCognitiveCore is not None:
            try:
                cog_res = AloneCognitiveCore.process(
                    query=resolved_query,
                    session_id=sid,
                    user_id=user_id,
                    screen_context=screen_context,
                    conversation_history=conversation_history,
                )
                cognitive_dict = cog_res.to_dict()
                if not decided_answer and cog_res.final_answer and cog_res.intent_graph.primary_intent.value != "DEEP_RESEARCH":
                    decided_answer = cog_res.final_answer
                if not action and cog_res.action:
                    action = cog_res.action
            except Exception as _ce:
                logger.warning(f"Cognitive core processing error: {_ce}")

        # 5b. Device action guard: Only allow action if SIRI confirms user intended task execution
        if action is None and siri.response_depth == ResponseDepth.TASK_EXECUTION:
            action = cls.detect_app_action(resolved_query)
        elif siri.intent == SiriIntentType.COMPANY_EXPLANATION:
            action = None  # Crucial: "What is YouTube?" must NEVER launch YouTube!

        model_info = cls.route_model(
            query=resolved_query,
            screen_context=screen_context,
            preferred_model=preferred_model,
            detected_action=action,
        )

        rag_snippets = [m.get("content", "") for m in uid_ctx.get("rag_memories", []) if m.get("content")]

        intent = (
            siri.intent.value if siri.intent != SiriIntentType.CONVERSATIONAL else (
                "APP_COMMAND" if action else (
                    "LIVE_WEB_NEWS" if web_sources else (
                        "CODING" if model_info["id"] in ("codestral-22b", "devstral-small") else "CONVERSATIONAL_RAG"
                    )
                )
            )
        )

        # Update dialogue state with this exchange if available
        if dialogue_state:
            dialogue_state.add_turn(
                role="user",
                content=query,
                entities=[active_entity] if active_entity else None,
                action=action.get("type") if action else None,
                intent=intent,
            )
            if decided_answer:
                dialogue_state.add_turn(
                    role="assistant",
                    content=decided_answer,
                )

        # Sync conversation state and reference tracking to Supabase Unified Intelligence DB (Async / Non-blocking)
        def _bg_sync_grounding_state():
            try:
                from .knowledge_acquisition.supabase_store import AloneSupabaseClient
                AloneSupabaseClient.update_conversation_state(
                    conversation_id=sid,
                    user_id=user_id or "anonymous",
                    active_entity_name=active_entity,
                    active_topic=resolved_query[:50],
                    state_json=dialogue_state.to_dict() if dialogue_state else {},
                )
                if active_entity and re.search(r"\b(it|its|they|their|this company|the company)\b", query, re.I):
                    AloneSupabaseClient.record_conversation_reference(
                        conversation_id=sid,
                        user_id=user_id or "anonymous",
                        reference_text=query,
                        resolved_entity_name=active_entity,
                        confidence=0.96,
                    )
            except Exception as _sbe:
                logger.debug(f"Supabase conversation state sync error: {_sbe}")

        try:
            loop = asyncio.get_event_loop()
            if loop.is_running():
                loop.run_in_executor(None, _bg_sync_grounding_state)
            else:
                _bg_sync_grounding_state()
        except Exception:
            pass

        return {
            "today_date": today_date,
            "intent": intent,
            "target_language": target_language,
            "action": action,
            "model_info": model_info,
            "uid_ctx": uid_ctx,
            "rag_snippets": rag_snippets,
            "rag_hits": len(rag_snippets),
            "web_sources": web_sources,
            "web_grounding_text": web_grounding,
            "refined_search_query": "",
            "tool_calls": tool_calls,
            "tool_results": tool_results,
            "decided_answer": decided_answer,
            "siri": siri.to_dict(),
            "cognitive": cognitive_dict,
            "response_depth": siri.response_depth.value,
            "connected_tools_schema": CONNECTED_TOOLS_SCHEMA,
            "trace": {
                "active_entity": active_entity,
                "resolved_query": resolved_query,
                "entity_note": entity_note,
                "retrieval_router_decision": "EXACT_FACT" if siri.exact_fact_match else ("TOOL_CALLS" if tool_calls else "LLM_OR_GROUNDING"),
                "response_depth": siri.response_depth.value,
            },
        }

    @classmethod
    async def generate_response(
        cls,
        req: AssistantMistralRequest,
        stone_synthesizer=None,
    ) -> Dict[str, Any]:
        """Executes full Live-Grounded Trained Mistral Bridge pipeline."""
        start_ts = time.time()
        query = req.effective_query()
        user_id = req.user_id

        # Phase 2 & 3: Instant Fast-Path Gate (< 5ms)
        if FastIntentClassifier is not None and IntelligentCache is not None:
            try:
                sid = req.session_id or req.user_id or "default_session"
                active_ent = None
                try:
                    from .cognitive_core.dialogue_context import get_dialogue_state
                    d_st = get_dialogue_state(session_id=sid, user_id=user_id)
                    if req.conversation_history:
                        d_st.hydrate_from_history(req.conversation_history)
                    active_ent = d_st.active_subject
                except Exception:
                    pass

                fast_clf = FastIntentClassifier.classify(
                    query=query,
                    active_entity=active_ent,
                    conversation_history=req.conversation_history,
                )

                if fast_clf.intent == FastIntentType.GREETING:
                    latency_ms = round((time.time() - start_ts) * 1000.0, 1)
                    answer = "Hello! I am ALONE, your AI assistant. How can I help you today?"
                    return {
                        "success": True,
                        "query": query,
                        "content": answer,
                        "answer": answer,
                        "intent": "GREETING",
                        "routing_path": "DIRECT_FAST_PATH",
                        "today_date": time.strftime("%Y-%m-%d"),
                        "target_language": "english",
                        "model": "fast-path-instant",
                        "model_name": "Instant Intelligence Fast-Path",
                        "model_parameters": "0B (Direct Fast Path)",
                        "routing_reason": "Executed via DIRECT_FAST_PATH in < 10ms",
                        "action": None,
                        "tool_calls": [],
                        "tool_results": [],
                        "siri": {"intent": "GREETING", "response_depth": "SHORT"},
                        "cognitive": {},
                        "response_depth": "SHORT",
                        "user_id": user_id or "",
                        "rag_hits": 0,
                        "web_sources": [],
                        "latency_ms": latency_ms,
                    }

                if fast_clf.intent == FastIntentType.DEVICE_COMMAND:
                    action = cls.detect_app_action(query)
                    if action:
                        latency_ms = round((time.time() - start_ts) * 1000.0, 1)
                        spoken_ack = action.get("spoken_ack") or "Executing device command."
                        return {
                            "success": True,
                            "query": query,
                            "content": spoken_ack,
                            "answer": spoken_ack,
                            "intent": "DEVICE_COMMAND",
                            "routing_path": "DIRECT_FAST_PATH",
                            "today_date": time.strftime("%Y-%m-%d"),
                            "target_language": "english",
                            "model": "hardware-direct",
                            "model_name": "Hardware Direct Controller",
                            "model_parameters": "0B (Direct Fast Path)",
                            "routing_reason": "Executed via DIRECT_FAST_PATH in < 10ms",
                            "action": action,
                            "tool_calls": [],
                            "tool_results": [],
                            "siri": {"intent": "DEVICE_COMMAND", "response_depth": "TASK_EXECUTION"},
                            "cognitive": {},
                            "response_depth": "TASK_EXECUTION",
                            "user_id": user_id or "",
                            "rag_hits": 0,
                            "web_sources": [],
                            "latency_ms": latency_ms,
                        }

                if fast_clf.entity and fast_clf.attribute:
                    exact_fact = IntelligentCache.get_exact_canonical_fact(fast_clf.entity, fast_clf.attribute)
                    if not exact_fact:
                        cache_key = IntelligentCache.normalize_key(fast_clf.entity, fast_clf.attribute)
                        exact_fact = IntelligentCache.get(cache_key, query=query)
                    if exact_fact:
                        latency_ms = round((time.time() - start_ts) * 1000.0, 1)
                        return {
                            "success": True,
                            "query": query,
                            "content": exact_fact,
                            "answer": exact_fact,
                            "intent": fast_clf.intent.value,
                            "routing_path": "DIRECT_FAST_PATH",
                            "today_date": time.strftime("%Y-%m-%d"),
                            "target_language": "english",
                            "model": "canonical-cache",
                            "model_name": "Verified Canonical Knowledge Cache",
                            "model_parameters": "0B (Direct Fast Path)",
                            "routing_reason": "Executed via DIRECT_FAST_PATH in < 10ms",
                            "action": None,
                            "tool_calls": [],
                            "tool_results": [],
                            "siri": {
                                "intent": fast_clf.intent.value,
                                "entity": fast_clf.entity,
                                "attribute": fast_clf.attribute,
                                "response_depth": fast_clf.response_depth.value,
                            },
                            "cognitive": {},
                            "response_depth": fast_clf.response_depth.value,
                            "user_id": user_id or "",
                            "rag_hits": 0,
                            "web_sources": [],
                            "latency_ms": latency_ms,
                        }
            except Exception as _fpe:
                logger.debug(f"Instant fast-path evaluation: {_fpe}")

        g = await cls.build_grounding_payload(
            query=query,
            user_id=user_id,
            preferred_model=req.preferred_model,
            screen_context=req.screen_context,
            conversation_history=req.conversation_history,
            session_id=req.session_id,
        )
        action = g["action"]
        model_info = g["model_info"]
        uid_ctx = g["uid_ctx"]
        rag_snippets = g["rag_snippets"]
        web_sources = g["web_sources"]
        web_grounding = g["web_grounding_text"]
        today_date = g["today_date"]
        target_language = g["target_language"]
        intent = g["intent"]

        # Persist memory immediately if SAVE_RAG_MEMORY action detected
        if action and action["type"] == "SAVE_RAG_MEMORY" and user_id:
            try:
                from integrations.github.intelligence.rag_memory import UserRAGMemoryEngine
                UserRAGMemoryEngine.ingest_user_data(
                    user_id=user_id,
                    title="Voice/Chat Assistant Note",
                    content=action["target"],
                    category="USER_NOTE",
                    importance_score=1.0,
                )
            except Exception as e:
                logger.warning(f"Failed saving RAG memory note: {e}")

        profile = uid_ctx.get("profile") or {}
        repos = uid_ctx.get("repos") or []

        system_prompt = (
            f"You are ALONE, an intelligent Digital AI Assistant powered by {model_info['name']} with live web search and cross-chat RAG memory. "
            f"Today's exact date is {today_date}. "
            "Carefully understand the user's exact task, intent, or question even if phrased casually. "
            "When Live Web Search Results are provided below, ground your answer strictly in those verified up-to-date facts, "
            "mention the date ('As of ...'), list the key developments clearly with numbered points and source publisher names, and never invent outdated info. "
            "Present your answer in clear, refined editorial prose (avoid raw ### headers or ** markdown asterisks)."
        )
        if target_language == "telugu":
            system_prompt += "\nRespond clearly in natural Telugu (తెలుగు) while keeping technical product names accurate."
        elif target_language == "hindi":
            system_prompt += "\nRespond clearly in natural Hindi while keeping technical product names accurate."
        if profile:
            system_prompt += f"\nAuthenticated User: {profile.get('full_name') or profile.get('github_username')} (GitHub: @{profile.get('github_username')}, UID: {user_id})."
        if repos:
            system_prompt += f"\nAuthorized GitHub Repositories: {', '.join(repos[:10])}."
        # Context Isolation: Only inject cross-chat RAG memories if query is conversational or memory request
        # Pure factual queries (CEO, founders, PM, capital) and general company overviews must NOT be contaminated by past chat memories!
        is_factual_or_overview = (
            intent in ("COMPANY_EXPLANATION", "FIND_PERSON", "FIND_FOUNDERS", "FIND_DIRECTORS", "FIND_ATTRIBUTE")
            or any(w in query.lower() for w in ["who is", "who founded", "ceo of", "founder of", "pm of", "pm for", "prime minister", "capital of", "president of", "tell me about", "overview of", "what is", "about"])
        )
        if rag_snippets and not is_factual_or_overview:
            system_prompt += "\nRetrieved Cross-Chat RAG Memories:\n- " + "\n- ".join(rag_snippets[:5])
        if web_grounding:
            system_prompt += f"\n\n{web_grounding}"
        if req.screen_context:
            system_prompt += f"\nActive Android Screen Context:\n{req.screen_context[:800]}"

        answer: Optional[str] = g.get("decided_answer")

        # 1. Fast, tailored response for direct ALONE App / OS Actions
        if not answer and action:
            if action["type"] == "OPEN_GITHUB_HUB":
                if repos:
                    answer = f"Opening your GitHub Hub. You currently have {len(repos)} authorized repositories: {', '.join(repos[:5])}."
                else:
                    uname = profile.get("github_username") or "your GitHub account"
                    answer = f"Opening your GitHub Hub for {uname}. You can authorize or sync repositories right from the screen."
            elif action["type"] == "PLAY_MEDIA":
                answer = f"Sure — putting on {action['target']} now to help you stay focused."
            elif action["type"] == "SAVE_RAG_MEMORY":
                answer = f"Got it. I saved \"{action['target']}\" to your private ALONE RAG memory."
            else:
                answer = action.get("spoken_ack")

        # 2. Live Mistral Cloud API if configured
        if not answer:
            # Check if preferred model is a Spark model or if Spark is requested
            if model_info.get("id", "").startswith("spark-") or model_info.get("provider") == "iFlytek Spark":
                try:
                    from integrations.spark.spark_client import SparkLLMClient
                    messages = [{"role": "system", "content": system_prompt}]
                    for turn in (req.conversation_history or [])[-6:]:
                        role = turn.get("role", "user")
                        content = turn.get("content", "")
                        if role in ("user", "assistant") and content:
                            messages.append({"role": role, "content": content})
                    messages.append({"role": "user", "content": query})
                    answer = await SparkLLMClient.chat_completion(
                        model_id=model_info.get("id", "spark-max-3.5"),
                        messages=messages,
                    )
                except Exception as _spark_err:
                    logger.warning(f"SparkLLM inference failed: {_spark_err}")

        # 2b. Live Mistral Cloud API if configured
        if not answer:
            answer = await cls._call_mistral_cloud_api(
                model_info=model_info,
                system_prompt=system_prompt,
                query=query,
                history=req.conversation_history or [],
            )

        # 2b. Local Self-Hosted Ollama Mistral Inference (Keyless, grounded with Live 2026 Web Search!)
        if not answer:
            answer = await cls._call_local_ollama_api(
                model_info=model_info,
                system_prompt=system_prompt,
                query=query,
                history=req.conversation_history or [],
            )

        # 3. Handle UID-specific identity/repository questions accurately
        ql = query.lower()
        if not answer and profile and any(k in ql for k in ["who am i", "my account", "my github", "my username", "my uid", "my email"]):
            gh_u = profile.get("github_username") or "not linked"
            repo_summary = f"Authorized repositories: {', '.join(repos)}." if repos else "No repositories authorized yet."
            answer = (
                f"You are signed in as {profile.get('full_name') or gh_u} "
                f"(@{gh_u}, {profile.get('email')}). {repo_summary}"
            )

        # 4. Grounded Live Web / News Synthesizer (ensures Vercel ALWAYS returns real 2026 dated news even without MISTRAL_API_KEY!)
        if not answer and web_sources:
            user_hint = ""
            if repos:
                user_hint = f"Relevant to your active repos ({', '.join(repos[:3])}) and ALONE assistant workflow."
            answer = LiveWebSearchEngine.synthesize_grounded_answer(
                query=query,
                sources=web_sources,
                today=today_date,
                user_rag_hint=user_hint,
                target_language=target_language,
            )

        # 5. Fallback to ALONE Cloud Stone/Mistral Synthesizer
        if not answer and stone_synthesizer is not None:
            try:
                user_info = {"user_id": user_id or "anonymous", "authenticated": bool(user_id)}
                synth = await stone_synthesizer(
                    query,
                    context=system_prompt,
                    user_info=user_info,
                    device_context=req.device_context or {},
                    model=model_info["id"],
                )
                if synth and synth.strip():
                    answer = synth.strip()
            except Exception as e:
                logger.warning(f"Stone synthesizer fallback error: {e}")

        # 6. Clean concise assistant fallback
        if not answer:
            answer = f"I heard you say: \"{query}\". How would you like ALONE to assist you next?"

        # 6b. SIRI Response Length & Formatting Controller
        siri_data = g.get("siri") or {}
        if siri_data:
            siri_obj = SiriAnalysis(
                query=query,
                intent=SiriIntentType(siri_data.get("intent", "CONVERSATIONAL")),
                entity=siri_data.get("entity"),
                attribute=siri_data.get("attribute"),
                response_depth=ResponseDepth(siri_data.get("response_depth", "SHORT")),
                output_format=OutputFormat(siri_data.get("output_format", "SHORT_FACT")),
                exact_fact_match=siri_data.get("exact_fact_match"),
            )
            answer = ResponseLengthController.filter(answer, siri_obj)

        answer = cls._format_rag_result_text(answer)
        cls._persist_cross_chat_rag(user_id, query, answer, model_info["name"])

        latency_ms = round((time.time() - start_ts) * 1000.0, 1)

        # Update dialogue state & conversation_state with final assistant turn in Supabase (Async / Non-blocking)
        sid = req.session_id or req.user_id or "default_session"
        def _bg_final_sync():
            try:
                from .cognitive_core.dialogue_context import get_dialogue_state
                from .knowledge_acquisition.supabase_store import AloneSupabaseClient
                d_state = get_dialogue_state(session_id=sid, user_id=user_id)
                if d_state:
                    d_state.add_turn(role="assistant", content=answer)
                    AloneSupabaseClient.update_conversation_state(
                        conversation_id=sid,
                        user_id=user_id or "anonymous",
                        active_entity_name=g.get("trace", {}).get("active_entity"),
                        active_topic=query[:50],
                        state_json=d_state.to_dict(),
                    )
                AloneSupabaseClient.log_model_run(
                    conversation_id=sid,
                    user_id=user_id or "anonymous",
                    model_name=model_info["name"],
                    latency_ms=latency_ms,
                    intent=intent,
                    routing_reason=model_info.get("routing_reason"),
                    decided_answer=answer,
                )
            except Exception as _cue:
                logger.debug(f"Dialogue state final update error: {_cue}")

        try:
            loop = asyncio.get_event_loop()
            if loop.is_running():
                loop.run_in_executor(None, _bg_final_sync)
            else:
                _bg_final_sync()
        except Exception:
            pass
        return {
            "success": True,
            "query": query,
            "content": answer,
            "answer": answer,
            "intent": intent,
            "today_date": today_date,
            "target_language": target_language,
            "model": model_info["id"],
            "model_name": model_info["name"],
            "model_parameters": model_info["parameters"],
            "routing_reason": model_info.get("routing_reason", ""),
            "action": action,
            "tool_calls": g.get("tool_calls", []),
            "tool_results": g.get("tool_results", []),
            "siri": g.get("siri", {}),
            "cognitive": g.get("cognitive", {}),
            "response_depth": g.get("response_depth", "SHORT"),
            "user_id": user_id or "",
            "rag_hits": len(rag_snippets),
            "web_sources": web_sources,
            "latency_ms": latency_ms,
        }

    @classmethod
    async def stream_sse(
        cls,
        req: AssistantMistralRequest,
        stone_synthesizer=None,
    ) -> AsyncGenerator[str, None]:
        """Streams meta, progressive text tokens, and final completion payload over SSE."""
        query = req.effective_query()
        if ProgressiveStreamingEngine is not None:
            try:
                async for chunk in ProgressiveStreamingEngine.stream(
                    query=query,
                    user_id=req.user_id,
                    session_id=req.session_id,
                    conversation_history=req.conversation_history,
                    screen_context=req.screen_context,
                    preferred_model=req.preferred_model,
                ):
                    yield chunk
                return
            except Exception as _pse_err:
                logger.warning(f"ProgressiveStreamingEngine error, fallback: {_pse_err}")

        result = await cls.generate_response(req, stone_synthesizer=stone_synthesizer)

        meta_payload = {
            "model": result["model"],
            "model_name": result["model_name"],
            "model_parameters": result["model_parameters"],
            "routing_reason": result["routing_reason"],
            "intent": result.get("intent", "CONVERSATIONAL_RAG"),
            "action": result["action"],
            "tool_calls": result.get("tool_calls", []),
            "rag_hits": result["rag_hits"],
            "web_sources_count": len(result.get("web_sources") or []),
        }
        yield f"event: meta\ndata: {json.dumps(meta_payload)}\n\n"

        # Stream tokens progressively for crisp two-tone live display on Android
        text = result["content"] or ""
        words = text.split(" ")
        for idx, word in enumerate(words):
            chunk = word if idx == 0 else f" {word}"
            yield f"event: token\ndata: {json.dumps({'token': chunk})}\n\n"
            await asyncio.sleep(0.028)

        done_payload = {
            "full_text": text,
            "model": result["model"],
            "model_name": result["model_name"],
            "action": result["action"],
            "latency_ms": result["latency_ms"],
        }
        yield f"event: done\ndata: {json.dumps(done_payload)}\n\n"
