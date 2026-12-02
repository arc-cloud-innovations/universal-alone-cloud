"""Unit tests for ALONE Model Router, Model Registry, Routing Policy, and STONE 1.0 Brain."""

import pytest
from unittest.mock import AsyncMock, MagicMock

from backend.ai.config import AIConfig
from backend.ai.providers.base_provider import (
    BaseProvider,
    ModelCapability,
    ModelInfo,
    ModelResponse,
)
from backend.ai.router.model_registry import ModelRegistry
from backend.ai.router.routing_policy import RoutingPolicy, TaskType


class MockProvider(BaseProvider):
    """Mock provider for deterministic testing."""

    def __init__(self, name: str = "mock", should_fail: bool = False):
        super().__init__(name=name, default_model="mock-model")
        self.should_fail = should_fail
        self.calls = []

    async def generate(self, prompt: str, **kwargs) -> ModelResponse:
        self.calls.append(prompt)
        return ModelResponse(content=f"Response from {self.name}: {prompt}", provider_name=self.name, model_name=self.default_model)


def test_ai_config_defaults():
    config = AIConfig()
    assert config.default_provider == "stone"
    assert config.fallback_provider == "none"
    assert config.fallback_enabled is False


def test_model_registry_defaults_and_lookup():
    registry = ModelRegistry()
    stone_model = registry.get_model("stone-1.0")
    assert stone_model is not None
    assert stone_model.provider == "stone"
    assert ModelCapability.CHAT in stone_model.capabilities

    research_model = registry.get_model("stone-1.0-research")
    assert research_model is not None
    assert research_model.provider == "stone"
    assert ModelCapability.REASONING in research_model.capabilities
