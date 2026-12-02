"""
ALONE Capability Resolver
=========================
Analyzes incoming user tasks, query keywords, input attachments, and latency
preferences to resolve the required set of model capabilities and task category.
"""

import re
from dataclasses import dataclass, field
from enum import Enum
from typing import Set, Optional, Dict, Any, List
from backend.ai.providers.base_provider import ModelCapability


class LatencyTier(str, Enum):
    FAST = "fast"          # Low-latency, fast turnarounds (e.g. Ministral 3B/8B, Mistral Small 4)
    BALANCED = "balanced"  # Standard interactive balance (e.g. Mistral Medium 3.5)
    DEEP = "deep"          # Maximum reasoning depth / research (e.g. Mistral Large 3)


class ComplexityTier(str, Enum):
    LOW = "low"
    MEDIUM = "medium"
    HIGH = "high"


@dataclass
class CapabilityRequirements:
    """Resolved capability requirements for a given task execution."""
    task: str
    capabilities: Set[ModelCapability] = field(default_factory=set)
    latency_tier: LatencyTier = LatencyTier.BALANCED
    complexity: ComplexityTier = ComplexityTier.MEDIUM
    requires_vision: bool = False
    requires_tools: bool = False
    requires_reasoning: bool = False
    requires_ocr: bool = False
    requires_audio: bool = False
    requires_lean: bool = False
    context_tokens_estimate: int = 2048


class CapabilityResolver:
    """Resolves task specifications into formal model capability requirements."""

    def resolve(
        self,
        task: str = "chat",
        query: str = "",
        has_image: bool = False,
        has_document: bool = False,
        has_audio: bool = False,
        requires_tools: bool = False,
        requires_reasoning: bool = False,
        requires_vision: bool = False,
        complexity: Optional[str] = None,
        latency: Optional[str] = None,
    ) -> CapabilityRequirements:
        """Determines the exact capabilities required for the request."""
        caps: Set[ModelCapability] = set()
        lower_query = query.lower()

        # Parse complexity
        c_tier = ComplexityTier.MEDIUM
        if complexity:
            try:
                c_tier = ComplexityTier(complexity.lower())
            except ValueError:
                pass
        elif len(lower_query) > 300 or "compare" in lower_query or "synthesize" in lower_query or task.lower() in ("research", "reasoning"):
            c_tier = ComplexityTier.HIGH
        elif task.lower() == "fast_chat":
            c_tier = ComplexityTier.LOW

        # Parse latency
        l_tier = LatencyTier.BALANCED
        if latency:
            try:
                l_tier = LatencyTier(latency.lower())
            except ValueError:
                pass
        elif task.lower() == "fast_chat":
            l_tier = LatencyTier.FAST
        elif c_tier == ComplexityTier.HIGH or task.lower() in ("research", "reasoning"):
            l_tier = LatencyTier.DEEP


        # 1. Lean formal proving detection
        is_lean = (
            "lean 4" in lower_query or "lean4" in lower_query or
            "formal proof" in lower_query or "mathlib" in lower_query or
            task.lower() == "lean"
        )
        if is_lean:
            caps.add(ModelCapability.LEAN_PROOF)
            caps.add(ModelCapability.REASONING)
            caps.add(ModelCapability.CODING)
            return CapabilityRequirements(
                task="lean",
                capabilities=caps,
                latency_tier=LatencyTier.DEEP,
                complexity=ComplexityTier.HIGH,
                requires_lean=True,
                requires_reasoning=True,
                requires_tools=requires_tools
            )

        # 2. Document & OCR Detection
        is_ocr = (
            has_document or task.lower() == "ocr" or
            any(w in lower_query for w in ["pdf", "invoice", "receipt", "document", "scan"])
        )
        if is_ocr and has_document:
            caps.add(ModelCapability.OCR)
            caps.add(ModelCapability.VISION)
            return CapabilityRequirements(
                task="ocr",
                capabilities=caps,
                latency_tier=LatencyTier.BALANCED,
                complexity=c_tier,
                requires_ocr=True,
                requires_vision=True
            )

        # 3. Audio & Voice
        if has_audio or task.lower() in ("audio", "voice", "transcribe"):
            caps.add(ModelCapability.AUDIO_TRANSCRIBE)
            return CapabilityRequirements(
                task="audio",
                capabilities=caps,
                latency_tier=LatencyTier.FAST,
                complexity=c_tier,
                requires_audio=True
            )

        # 4. Coding detection
        is_coding = (
            task.lower() in ("coding", "code") or
            any(w in lower_query for w in [
                "kotlin", "python", "java", "bug", "debug", "refactor",
                "function", "algorithm", "class ", "git ", "compile", "exception",
                "nullpointerexception", "stack trace"
            ])
        )
        if is_coding:
            caps.add(ModelCapability.CODING)
            caps.add(ModelCapability.REASONING)
            if requires_tools:
                caps.add(ModelCapability.TOOL_CALLING)
            return CapabilityRequirements(
                task="coding",
                capabilities=caps,
                latency_tier=l_tier,
                complexity=c_tier,
                requires_tools=requires_tools,
                requires_reasoning=True
            )

        # 5. Vision / Screen analysis
        is_vision = has_image or requires_vision or task.lower() == "vision" or any(w in lower_query for w in [
            "screenshot", "image", "photo", "what's on my screen", "look at this"
        ])
        if is_vision:
            caps.add(ModelCapability.VISION)
            caps.add(ModelCapability.CHAT)

        # 6. Tool calling & Agent
        if requires_tools or task.lower() in ("agent", "device", "action"):
            caps.add(ModelCapability.TOOL_CALLING)
            caps.add(ModelCapability.AGENT)

        # 7. Reasoning
        if requires_reasoning or c_tier == ComplexityTier.HIGH or task.lower() == "research":
            caps.add(ModelCapability.REASONING)
            caps.add(ModelCapability.AGENT)

        # Default chat capability
        caps.add(ModelCapability.CHAT)
        caps.add(ModelCapability.MULTILINGUAL)

        return CapabilityRequirements(
            task=task,
            capabilities=caps,
            latency_tier=l_tier,
            complexity=c_tier,
            requires_vision=is_vision,
            requires_tools=requires_tools or ModelCapability.TOOL_CALLING in caps,
            requires_reasoning=requires_reasoning or ModelCapability.REASONING in caps
        )
