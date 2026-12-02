"""ALONE Routing Policy — Powered by STONE 1.0.
Resolves incoming requests to STONE 1.0 Foundation and Research Models.
Zero external LLM dependencies.
"""

from enum import Enum
from dataclasses import dataclass, field
from typing import List, Tuple, Optional, Set
from backend.ai.providers.base_provider import ModelCapability


class TaskType(str, Enum):
    CHAT = "chat"
    PLANNING = "planning"
    TOOL_USE = "tool_use"
    REASONING = "reasoning"
    RESEARCH = "research"
    VISION = "vision"
    CODE = "code"


@dataclass
class RouteSelection:
    provider: str
    model: str
    fallbacks: List[Tuple[str, str]] = field(default_factory=list)
    reason: str = ""


class RoutingPolicy:
    """Policy mapping capability requirements and task domains to STONE 1.0 models."""

    def __init__(self, default_provider: str = "stone", fallback_provider: str = "none"):
        self.default_provider = default_provider
        self.fallback_provider = fallback_provider
        self.stone_chat = "stone-1.0"
        self.stone_research = "stone-1.0-research"

    def resolve(
        self,
        task_type: TaskType,
        provider_override: Optional[str] = None,
        model_override: Optional[str] = None,
        capabilities: Optional[Set[ModelCapability]] = None,
    ) -> Tuple[str, str, List[Tuple[str, str]]]:
        if provider_override and model_override:
            return provider_override, model_override, []

        provider = "stone"
        if task_type in (TaskType.RESEARCH, TaskType.REASONING):
            model = self.stone_research
        else:
            model = self.stone_chat

        return provider, model, []
