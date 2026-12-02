"""ALONE Model 1 — Shared Inference Interface.
Exposes a clean, capability-neutral interface for Conversation and Reasoning
to access the single shared foundation neural network.
"""

from typing import Dict, Any, Optional, List
import logging
from model_1.general_intelligence.foundation.inference_engine import SharedInferenceEngine
from model_1.general_intelligence.foundation.model_loader import FoundationModelLoader

logger = logging.getLogger("ALONE.Model1.InferenceInterface")


class InferenceInterface:
    """Unified interface for dispatching inference tasks to the shared foundation model."""

    def __init__(self, engine: Optional[SharedInferenceEngine] = None):
        self.engine = engine or SharedInferenceEngine()

    def invoke_model(
        self,
        prompt: str,
        messages: Optional[List[Dict[str, str]]] = None,
        temperature: Optional[float] = None,
        max_tokens: Optional[int] = None,
        top_p: Optional[float] = None,
        stop_sequences: Optional[List[str]] = None
    ) -> Dict[str, Any]:
        """Dispatches an inference request to the shared foundation model."""
        return self.engine.generate(
            prompt=prompt,
            messages=messages,
            temperature=temperature,
            max_tokens=max_tokens,
            top_p=top_p,
            stop_sequences=stop_sequences
        )

    def get_shared_model_instance(self) -> Any:
        """Returns the underlying neural network instance to verify sharing."""
        return self.engine.loader.model

    def get_health(self) -> Dict[str, Any]:
        """Returns runtime health and performance metrics."""
        return self.engine.health_tracker.get_health_report()

