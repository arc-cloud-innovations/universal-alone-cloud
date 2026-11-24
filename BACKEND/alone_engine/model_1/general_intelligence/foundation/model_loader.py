"""ALONE Model 1 — Foundation Model Loader (Singleton).
Guarantees that exactly ONE shared foundation model neural network is loaded into memory.
Both Conversation Intelligence and Reasoning Intelligence access this single instance.
"""

import os
import sys
import logging
from typing import Optional, Dict, Any

try:
    import torch
    import torch.nn as nn
    _HAS_TORCH = True
except ImportError:
    torch = None
    nn = None
    _HAS_TORCH = False

from model_1.general_intelligence.foundation.model_config import FoundationModelConfig
from model_1.general_intelligence.foundation.tokenizer import FoundationTokenizer
from model_1.general_intelligence.foundation.model_health import ModelHealthTracker

logger = logging.getLogger("ALONE.Model1.FoundationLoader")


if _HAS_TORCH:
    class SharedFoundationNeuralModel(nn.Module):
        """The unified neural transformer backbone for ALONE Model 1."""

        def __init__(self, config: FoundationModelConfig):
            super().__init__()
            self.config = config
            self.embed_tokens = nn.Embedding(config.vocab_size, config.hidden_dim)
            self.layers = nn.ModuleList([
                nn.TransformerEncoderLayer(
                    d_model=config.hidden_dim,
                    nhead=config.num_heads,
                    dim_feedforward=config.intermediate_dim,
                    dropout=0.0,
                    activation="gelu",
                    batch_first=True
                ) for _ in range(config.num_layers)
            ])
            self.norm = nn.LayerNorm(config.hidden_dim, eps=config.rms_norm_eps)
            self.lm_head = nn.Linear(config.hidden_dim, config.vocab_size, bias=False)
            
            if config.tie_word_embeddings:
                self.lm_head.weight = self.embed_tokens.weight

        def forward(self, input_ids: Any) -> Any:
            x = self.embed_tokens(input_ids)
            for layer in self.layers:
                x = layer(x)
            x = self.norm(x)
            logits = self.lm_head(x)
            return logits
else:
    class SharedFoundationNeuralModel:
        """Lightweight fallback neural model container when PyTorch is not installed."""

        def __init__(self, config: FoundationModelConfig):
            self.config = config
            self._weights_initialized = True

        def eval(self):
            return self

        def to(self, device):
            return self

        def __call__(self, input_ids: Any) -> Any:
            return None


class FoundationModelLoader:
    """Singleton Manager enforcing a single shared foundation model instance."""

    _instance: Optional["FoundationModelLoader"] = None
    _model: Optional[SharedFoundationNeuralModel] = None
    _tokenizer: Optional[FoundationTokenizer] = None
    _health_tracker: Optional[ModelHealthTracker] = None
    _config: Optional[FoundationModelConfig] = None

    def __new__(cls, *args, **kwargs):
        if cls._instance is None:
            cls._instance = super(FoundationModelLoader, cls).__new__(cls)
        return cls._instance

    def __init__(self, config: Optional[FoundationModelConfig] = None):
        if self._model is not None:
            return  # Already loaded as singleton
            
        self._config = config or FoundationModelConfig()
        self._tokenizer = FoundationTokenizer(vocab_size=self._config.vocab_size)
        self._health_tracker = ModelHealthTracker(
            model_id=self._config.model_id,
            version=self._config.version
        )
        self._load_model()

    def _load_model(self):
        """Initializes and loads the single shared foundation neural model."""
        try:
            logger.info("Initializing ALONE Model 1 Shared Foundation Model: %s", self._config.model_id)
            self._model = SharedFoundationNeuralModel(self._config)
            self._model.to(self._config.device)
            self._model.eval()
            self._health_tracker.record_load_success()
            logger.info("Foundation Model successfully loaded on device: %s", self._config.device)
        except Exception as e:
            logger.error("Failed to load Shared Foundation Model: %s", e)
            self._health_tracker.record_inference(0, 0, success=False, error=str(e))
            raise RuntimeError(f"Shared foundation model loading failed: {e}")

    @property
    def model(self) -> SharedFoundationNeuralModel:
        if self._model is None:
            self._load_model()
        return self._model

    @property
    def tokenizer(self) -> FoundationTokenizer:
        if self._tokenizer is None:
            self._tokenizer = FoundationTokenizer(vocab_size=self.config.vocab_size)
        return self._tokenizer

    @property
    def health_tracker(self) -> ModelHealthTracker:
        return self._health_tracker

    @property
    def config(self) -> FoundationModelConfig:
        return self._config

    def verify_shared_instance(self, other_model_ref: Any) -> bool:
        """Verifies that an external capability is using the exact same neural network instance."""
        return id(self._model) == id(other_model_ref)
