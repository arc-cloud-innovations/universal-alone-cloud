"""ALONE AI Configuration Module — STONE 1.0.
Centralized configuration management for Stone 1.0 AI engine and research retrieval.
Zero external LLM dependencies.
"""

import os
from dataclasses import dataclass, field
from typing import Optional


@dataclass
class AIConfig:
    """Configuration for ALONE STONE 1.0 Engine."""

    default_provider: str = field(
        default_factory=lambda: os.environ.get("ALONE_AI_PROVIDER", "stone").lower()
    )
    fallback_provider: str = "none"
    fallback_enabled: bool = False
    default_model: str = "stone-1.0"
    ollama_model: str = "stone-1.0"

    # Stone 1.0 Foundation Model settings
    stone_checkpoint_path: str = field(
        default_factory=lambda: os.environ.get("STONE_CHECKPOINT_PATH", "checkpoints/stone_final.pt")
    )
    stone_tokenizer_path: str = field(
        default_factory=lambda: os.environ.get("STONE_TOKENIZER_PATH", "stone_tokenizer.json")
    )
    stone_max_context_length: int = 4096

    # Operational settings
    request_timeout: float = 30.0
    max_retries: int = 2
    temperature: float = 0.2
    max_tokens: int = 500

    def validate(self) -> None:
        pass


_ai_config = AIConfig()


def get_ai_config() -> AIConfig:
    return _ai_config
