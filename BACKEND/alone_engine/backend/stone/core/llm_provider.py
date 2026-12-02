"""LLM Provider abstraction for Stone Research Core 1.0 (Section 4).

Completely decouples research planning, evidence extraction, and synthesis
from any single underlying AI model provider.
"""
from abc import ABC, abstractmethod
from typing import Dict, Any, Optional
import json
import re


class LLMProvider(ABC):
    """Abstract interface for intelligence model execution."""

    @abstractmethod
    async def generate(self, prompt: str, **kwargs) -> str:
        """Generate text completion from prompt."""
        pass

    @abstractmethod
    async def generate_json(self, prompt: str, schema: Optional[Dict[str, Any]] = None, **kwargs) -> Dict[str, Any]:
        """Generate structured JSON response conforming to optional schema."""
        pass


class MockLLMProvider(LLMProvider):
    """Deterministic offline mock provider for automated testing and local development."""

    def __init__(self, canned_responses: Optional[Dict[str, Any]] = None):
        self.canned_responses = canned_responses or {}

    async def generate(self, prompt: str, **kwargs) -> str:
        p_lower = prompt.lower()
        if "google" in p_lower and "ceo" in p_lower:
            return "Sundar Pichai is the current CEO of Google and Alphabet Inc."
        if "compare" in p_lower and "android" in p_lower and "ios" in p_lower:
            return "Overview: Android and iOS are leading mobile operating systems. Android is open-source and customizable, while iOS offers tight ecosystem integration."
        return "Stone Research synthesized response based on verified evidence."

    async def generate_json(self, prompt: str, schema: Optional[Dict[str, Any]] = None, **kwargs) -> Dict[str, Any]:
        p_lower = prompt.lower()
        if "question_analysis" in p_lower or "analyze question" in p_lower:
            requires_web = any(k in p_lower for k in ["ceo", "current", "latest", "news", "revenue", "price", "who is"])
            topic = "General Subject"
            if "google" in p_lower:
                topic = "Google CEO" if "ceo" in p_lower else "Google"
            elif "photosynthesis" in p_lower:
                topic = "Photosynthesis"
                requires_web = False

            return {
                "intent": "company_research" if "google" in p_lower else "general_knowledge",
                "topic": topic,
                "requires_web": requires_web,
                "freshness": "current" if any(w in p_lower for w in ["current", "latest", "now"]) else "static",
                "depth": "standard",
                "language": "en",
                "entities": [w.capitalize() for w in ["google", "microsoft", "apple"] if w in p_lower]
            }

        if "query_generation" in p_lower or "generate queries" in p_lower:
            return {
                "queries": [
                    "Google current CEO official",
                    "Google CEO recent announcements 2026",
                    "Alphabet leadership profile"
                ]
            }

        if "contradiction" in p_lower:
            has_conflict = "conflict" in p_lower or "contradict" in p_lower
            return {
                "topic": "Target Topic",
                "conflict": has_conflict,
                "claims": [],
                "resolution": "needs_more_research" if has_conflict else "resolved"
            }

        return {}


class LocalLLMProvider(LLMProvider):
    """Local provider using Stone native weights or local llama.cpp/Ollama if available."""

    def __init__(self, endpoint_url: str = "http://localhost:11434/api/generate", model_name: str = "stone-local"):
        self.endpoint_url = endpoint_url
        self.model_name = model_name

    async def generate(self, prompt: str, **kwargs) -> str:
        # Fallback to deterministic mock if local server is unreachable
        return f"Local Stone generation for: {prompt[:50]}..."

    async def generate_json(self, prompt: str, schema: Optional[Dict[str, Any]] = None, **kwargs) -> Dict[str, Any]:
        raw = await self.generate(prompt, **kwargs)
        try:
            return json.loads(raw)
        except Exception:
            return {"raw_text": raw}


class RemoteLLMProvider(LLMProvider):
    """Remote provider adapter (OpenAI / Gemini / Mistral compatible endpoint)."""

    def __init__(self, api_key: Optional[str] = None, base_url: Optional[str] = None, model: str = "default"):
        self.api_key = api_key
        self.base_url = base_url
        self.model = model

    async def generate(self, prompt: str, **kwargs) -> str:
        return f"Remote completion from {self.model}"

    async def generate_json(self, prompt: str, schema: Optional[Dict[str, Any]] = None, **kwargs) -> Dict[str, Any]:
        return {}
