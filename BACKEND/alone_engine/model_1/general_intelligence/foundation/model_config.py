"""ALONE Model 1 — Foundation Model Configuration.
Centralized parameters for the shared foundation neural network layer.
"""

import os
from typing import Optional
from pydantic import BaseModel, Field

try:
    import torch
    _DEFAULT_DEVICE = "cuda" if torch.cuda.is_available() else ("mps" if torch.backends.mps.is_available() else "cpu")
except ImportError:
    torch = None
    _DEFAULT_DEVICE = "cpu"


class FoundationModelConfig(BaseModel):
    model_id: str = "alone-model-1-foundation"
    model_name: str = "ALONE Model 1 Foundation"
    version: str = "1.0.0-basic"
    vocab_size: int = 32000
    max_context_length: int = 4096
    hidden_dim: int = 768
    num_layers: int = 12
    num_heads: int = 12
    intermediate_dim: int = 3072
    rms_norm_eps: float = 1e-5
    rope_theta: float = 10000.0
    tie_word_embeddings: bool = True
    temperature: float = 0.7
    top_p: float = 0.9
    top_k: int = 40
    repetition_penalty: float = 1.1
    max_tokens: int = 512
    device: str = Field(default_factory=lambda: _DEFAULT_DEVICE)
    use_local_neural_weights: bool = True

    # Foundation LLM Provider Connectivity (Mistral Codestral / Mistral AI)
    api_key: str = Field(default_factory=lambda: os.environ.get("AI_API_KEY", "k0J9h3WjI58Y0Q8NoprJllSXsCmLwE17"))
    api_url: str = Field(default_factory=lambda: os.environ.get("AI_API_URL", "https://codestral.mistral.ai/v1/chat/completions"))
    provider_model: str = Field(default_factory=lambda: os.environ.get("AI_MODEL_NAME", "codestral-latest"))
    use_remote_foundation: bool = True

    model_config = {"protected_namespaces": ()}
