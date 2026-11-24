"""
STONE 1.0 — Architecture Configuration
=======================================
Full parameter configuration for the STONE 1.0 Decoder-Only Transformer.
"""

import json
import os
from typing import Dict, Any


class StoneConfig:
    """Configuration class storing hyperparameters for the Stone 1.0 Transformer."""

    def __init__(
        self,
        name: str = "Stone",
        version: str = "1.0",
        architecture: str = "decoder_transformer",
        vocab_size: int = 32000,
        hidden_size: int = 768,
        num_layers: int = 12,
        num_attention_heads: int = 12,
        intermediate_size: int = 3072,
        max_context_length: int = 4096,
        rms_norm_eps: float = 1e-6,
        dropout: float = 0.0,
        tie_word_embeddings: bool = True,
        initializer_range: float = 0.02,
        use_rope: bool = True,
        rope_theta: float = 10000.0,
        **kwargs
    ):
        self.name = name
        self.version = version
        self.architecture = architecture
        self.vocab_size = vocab_size
        self.hidden_size = hidden_size
        self.num_layers = num_layers
        self.num_attention_heads = num_attention_heads
        self.head_dim = hidden_size // num_attention_heads
        self.intermediate_size = intermediate_size
        self.max_context_length = max_context_length
        self.rms_norm_eps = rms_norm_eps
        self.dropout = dropout
        self.tie_word_embeddings = tie_word_embeddings
        self.initializer_range = initializer_range
        self.use_rope = use_rope
        self.rope_theta = rope_theta

        for k, v in kwargs.items():
            setattr(self, k, v)

    def to_dict(self) -> Dict[str, Any]:
        return {
            "name": self.name,
            "version": self.version,
            "architecture": self.architecture,
            "vocab_size": self.vocab_size,
            "hidden_size": self.hidden_size,
            "num_layers": self.num_layers,
            "num_attention_heads": self.num_attention_heads,
            "head_dim": self.head_dim,
            "intermediate_size": self.intermediate_size,
            "max_context_length": self.max_context_length,
            "rms_norm_eps": self.rms_norm_eps,
            "dropout": self.dropout,
            "tie_word_embeddings": self.tie_word_embeddings,
            "initializer_range": self.initializer_range,
            "use_rope": self.use_rope,
            "rope_theta": self.rope_theta,
        }

    @classmethod
    def from_dict(cls, data: Dict[str, Any]) -> "StoneConfig":
        return cls(**data)

    def save(self, path: str):
        os.makedirs(os.path.dirname(os.path.abspath(path)), exist_ok=True)
        with open(path, "w", encoding="utf-8") as f:
            json.dump(self.to_dict(), f, indent=2)

    @classmethod
    def load(cls, path: str) -> "StoneConfig":
        with open(path, "r", encoding="utf-8") as f:
            data = json.load(f)
        return cls.from_dict(data)
