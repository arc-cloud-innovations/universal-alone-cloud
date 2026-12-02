"""Shared pipeline layer for ALONE Model 1 General Intelligence."""
from model_1.general_intelligence.shared.inference_interface import InferenceInterface
from model_1.general_intelligence.shared.input_processor import InputProcessor
from model_1.general_intelligence.shared.capability_router import CapabilityRouter
from model_1.general_intelligence.shared.context_pipeline import ContextPipeline
from model_1.general_intelligence.shared.response_formatter import ResponseFormatter

__all__ = [
    "InferenceInterface",
    "InputProcessor",
    "CapabilityRouter",
    "ContextPipeline",
    "ResponseFormatter"
]

