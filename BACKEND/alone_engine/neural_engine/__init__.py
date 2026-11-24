"""ALONE Modular Neural Engine Layer.

Provides clean submodule interfaces (embeddings, retrieval, analysis, prediction)
backed by the single authoritative SupabaseRAGMemoryEngine and Mistral intelligence gateway.
"""

from .embeddings.encoder import NeuralEncoder
from .retrieval.search import VectorRetriever
from .analysis.past_present import PastPresentAnalyzer
from .prediction.forecaster import FutureDecisionForecaster

__all__ = [
    "NeuralEncoder",
    "VectorRetriever",
    "PastPresentAnalyzer",
    "FutureDecisionForecaster",
]

