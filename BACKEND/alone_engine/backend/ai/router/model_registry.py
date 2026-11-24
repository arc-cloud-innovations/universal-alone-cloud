"""ALONE Model Registry — STONE 1.0.
Tracks STONE 1.0 Foundation Model and Research Engine capabilities.
Zero external LLM dependencies.
"""

from typing import Dict, List, Optional, Set, Any
from backend.ai.providers.base_provider import (
    ModelCapability,
    ModelInfo,
)


class ModelRegistry:
    """Configurable model catalog with lifecycle and capability resolution for Stone 1.0."""

    def __init__(self):
        self._models: Dict[str, ModelInfo] = {}
        self._register_default_models()

    def _register_default_models(self) -> None:
        """Register STONE 1.0 Foundation and Research models."""
        self.register(
            ModelInfo(
                name="stone-1.0",
                provider="stone",
                capabilities=[
                    ModelCapability.CHAT,
                    ModelCapability.REASONING,
                    ModelCapability.PLANNING,
                    ModelCapability.TOOL_USE,
                    ModelCapability.STREAMING,
                ],
                context_length=4096,
                description="STONE 1.0 - Independent Decoder-Only Transformer & Research Intelligence",
            )
        )
        self.register(
            ModelInfo(
                name="stone-1.0-research",
                provider="stone",
                capabilities=[
                    ModelCapability.REASONING,
                    ModelCapability.PLANNING,
                    ModelCapability.STREAMING,
                ],
                context_length=8192,
                description="STONE 1.0 Deep Research & Verification Engine",
            )
        )

    def register(self, model: ModelInfo) -> None:
        key = f"{model.provider}:{model.name}"
        self._models[key] = model
        self._models[model.name] = model

    def get_model(self, name_or_key: str) -> Optional[ModelInfo]:
        return self._models.get(name_or_key)

    def list_models(self) -> List[ModelInfo]:
        unique = {m.name: m for m in self._models.values()}
        return list(unique.values())


_registry = ModelRegistry()


def get_model_registry() -> ModelRegistry:
    return _registry
