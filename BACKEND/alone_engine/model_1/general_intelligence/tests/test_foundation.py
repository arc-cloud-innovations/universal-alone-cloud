"""Tests for ALONE Model 1 Foundation Layer.
Validates singleton model loading, tokenizer, shared inference engine, and health tracker.
"""

import pytest
import torch
from model_1.general_intelligence.foundation.model_config import FoundationModelConfig
from model_1.general_intelligence.foundation.tokenizer import FoundationTokenizer
from model_1.general_intelligence.foundation.model_loader import FoundationModelLoader
from model_1.general_intelligence.foundation.inference_engine import SharedInferenceEngine
from model_1.general_intelligence.foundation.model_health import ModelHealthTracker


def test_foundation_model_loader_singleton():
    """Verify that FoundationModelLoader produces a strict singleton instance."""
    loader1 = FoundationModelLoader()
    loader2 = FoundationModelLoader()
    assert loader1 is loader2, "FoundationModelLoader must be a strict singleton"
    assert loader1.model is loader2.model, "Must share the exact same neural network instance"
    assert id(loader1.model) == id(loader2.model), "Memory address must be identical"


def test_tokenizer_encode_decode():
    """Verify tokenizer encodes text to token IDs and reconstructs string cleanly."""
    tokenizer = FoundationTokenizer()
    text = "Hello ALONE Model 1!"
    tokens = tokenizer.encode(text)
    assert len(tokens) > 0, "Tokens must not be empty"
    decoded = tokenizer.decode(tokens)
    assert decoded == text, f"Decoded text '{decoded}' does not match original '{text}'"


def test_tokenizer_special_tokens():
    """Verify tokenizer handles special tokens properly."""
    tokenizer = FoundationTokenizer()
    prompt = "<|im_start|>user\nHello<|im_end|>"
    tokens = tokenizer.encode(prompt)
    assert 4 in tokens, "<|im_start|> id must be in tokens"
    assert 5 in tokens, "<|im_end|> id must be in tokens"


def test_shared_inference_engine_generation():
    """Verify the shared inference engine produces output and updates health metrics."""
    loader = FoundationModelLoader()
    engine = SharedInferenceEngine(loader)
    res = engine.generate("Hello world", max_tokens=10)
    assert res["status"] == "SUCCESS", "Inference must succeed"
    assert "token_count" in res
    assert res["token_count"] >= 0
    assert "latency_ms" in res


def test_model_health_tracker():
    """Verify health tracker captures status and operational statistics."""
    loader = FoundationModelLoader()
    health = loader.health_tracker.get_health_report()
    assert health["status"] == "HEALTHY"
    assert health["is_loaded"] is True
    assert "uptime_seconds" in health
    assert "memory_usage_mb" in health

