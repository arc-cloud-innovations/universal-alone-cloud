"""Unified Inference Engine & Model Interfaces."""
from dataclasses import dataclass
from typing import Optional, Dict, Any

@dataclass
class GenerationConfig:
    temperature: float = 0.3
    max_tokens: int = 1024
    top_p: float = 0.95
    stop_sequences: list = None

class ModelInterface:
    def complete(self, prompt: str, config: Optional[GenerationConfig] = None) -> str:
        raise NotImplementedError
