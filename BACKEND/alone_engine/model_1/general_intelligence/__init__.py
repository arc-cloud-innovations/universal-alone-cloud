"""ALONE Model 1 — General Intelligence (Basic Level).
Unified foundation module incorporating Conversation Intelligence and Reasoning Intelligence
over a single shared foundation model neural network.
"""

from model_1.general_intelligence.core import Model1GeneralIntelligence
from model_1.general_intelligence.foundation.model_loader import FoundationModelLoader
from model_1.general_intelligence.foundation.model_config import FoundationModelConfig
from model_1.general_intelligence.foundation.inference_engine import SharedInferenceEngine
from model_1.general_intelligence.data.response_schemas import (
    Model1Response, CapabilityType, ReasoningTrace, ValidationResult
)

__all__ = [
    "Model1GeneralIntelligence",
    "FoundationModelLoader",
    "FoundationModelConfig",
    "SharedInferenceEngine",
    "Model1Response",
    "CapabilityType",
    "ReasoningTrace",
    "ValidationResult"
]

