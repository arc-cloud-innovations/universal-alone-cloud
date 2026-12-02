"""Core abstractions and research engine for Stone Research Core 1.0."""
from backend.stone.core.llm_provider import (
    LLMProvider,
    MockLLMProvider,
    LocalLLMProvider,
    RemoteLLMProvider,
)
from backend.stone.core.research_limits import ResearchLimits
from backend.stone.core.research_state import ResearchState
from backend.stone.core.research_context import (
    PriorResearchContext,
    ResearchContextManager,
    context_manager,
)


def __getattr__(name: str):
    if name == "StoneResearchEngine":
        from backend.stone.core.research_engine import StoneResearchEngine
        return StoneResearchEngine
    raise AttributeError(f"module '{__name__}' has no attribute '{name}'")


__all__ = [
    "LLMProvider",
    "MockLLMProvider",
    "LocalLLMProvider",
    "RemoteLLMProvider",
    "ResearchLimits",
    "ResearchState",
    "PriorResearchContext",
    "ResearchContextManager",
    "context_manager",
    "StoneResearchEngine",
]
