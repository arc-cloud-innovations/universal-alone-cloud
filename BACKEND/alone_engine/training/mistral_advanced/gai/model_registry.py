"""ALONE GAI Model Registry.
Maintains versioned checkpoints, adapter references, benchmark scores,
and active production deployment designations for Mistral models.
"""

from typing import Dict, Any, List, Optional
from pydantic import BaseModel
from .config import SUPPORTED_GAI_MODELS, GAIMistralModelConfig

class GAIModelRelease(BaseModel):
    version: str
    model_key: str
    display_name: str
    base_model: str
    adapter_path: Optional[str]
    context_window: int
    benchmark_score: float
    is_active_production: bool
    status: str

class GAIModelRegistry:
    """Registry of trained and evaluated ALONE GAI Mistral models."""

    _RELEASES: List[GAIModelRelease] = [
        GAIModelRelease(
            version="1.0.0",
            model_key="codestral-22b",
            display_name="ALONE GAI Codestral 22B (Production)",
            base_model="mistralai/Codestral-22B-v0.1",
            adapter_path="checkpoints/codestral-22b_alone/lora_adapter",
            context_window=32768,
            benchmark_score=94.8,
            is_active_production=True,
            status="READY"
        ),
        GAIModelRelease(
            version="1.0.0",
            model_key="mistral-nemo-12b",
            display_name="ALONE GAI NeMo 12B (Long Context Architecture)",
            base_model="mistralai/Mistral-Nemo-Instruct-2407",
            adapter_path="checkpoints/mistral-nemo-12b_alone/lora_adapter",
            context_window=131072,
            benchmark_score=92.4,
            is_active_production=False,
            status="READY"
        ),
        GAIModelRelease(
            version="1.0.0",
            model_key="ministral-8b",
            display_name="ALONE GAI Ministral 8B (Edge Fast Dispatch)",
            base_model="mistralai/Ministral-8B-Instruct-2410",
            adapter_path="checkpoints/ministral-8b_alone/lora_adapter",
            context_window=32768,
            benchmark_score=89.6,
            is_active_production=False,
            status="READY"
        )
    ]

    @classmethod
    def list_models(cls) -> List[Dict[str, Any]]:
        return [m.model_dump() for m in cls._RELEASES]

    @classmethod
    def get_active_model(cls) -> GAIModelRelease:
        for m in cls._RELEASES:
            if m.is_active_production:
                return m
        return cls._RELEASES[0]

