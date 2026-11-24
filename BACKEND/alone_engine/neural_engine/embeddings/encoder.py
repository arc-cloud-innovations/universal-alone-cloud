"""Neural Encoder submodule: text chunking and 384-dim semantic vector embedding."""

from typing import List
from integrations.github.intelligence.rag_memory import SupabaseRAGMemoryEngine, VECTOR_DIMS


class NeuralEncoder:
    """Stateless encoder facade delegating to SupabaseRAGMemoryEngine."""

    VECTOR_DIMS = VECTOR_DIMS

    @staticmethod
    def chunk(text: str, max_chars: int = 600, overlap: int = 100) -> List[str]:
        return SupabaseRAGMemoryEngine.chunk_text(text, max_chars=max_chars, overlap=overlap)

    @staticmethod
    def encode(text: str, dims: int = VECTOR_DIMS) -> List[float]:
        return SupabaseRAGMemoryEngine.embed_text(text, dims=dims)

    @staticmethod
    def similarity(vec_a: List[float], vec_b: List[float]) -> float:
        return SupabaseRAGMemoryEngine.cosine_similarity(vec_a, vec_b)

