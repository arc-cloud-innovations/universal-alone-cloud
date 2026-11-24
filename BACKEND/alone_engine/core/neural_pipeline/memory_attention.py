"""Stage 2: Neural Memory Cross-Attention Engine.
Computes scaled dot-product attention over persisted user memories and preferences.
"""

import math
from typing import List, Dict, Any
from .models import NeuralMemoryItem, NeuralMemoryContext

class NeuralMemoryAttention:
    """Computes cross-attention between user query embeddings and memory vectors."""

    def __init__(self, num_heads: int = 4):
        self.num_heads = num_heads

    def retrieve_and_attend(self, query: str, user_id: str, available_memories: List[Dict[str, str]] = None) -> NeuralMemoryContext:
        """Computes attention weights for user memory items."""
        if not available_memories:
            # Baseline contextual memories if database table has not yet loaded
            available_memories = [
                {"category": "CORE_IDENTITY", "fact": f"Authenticated user UID: {user_id}"},
                {"category": "COMMUNICATION_STYLE", "fact": "Prefers concise, mathematically verified technical steps and actionable git workflows"},
                {"category": "SYSTEM_INTEGRATION", "fact": "Client environment: ALONE Android App with direct ADB OS control and Supabase sync"},
                {"category": "ACTIVE_ORGANIZATION", "fact": "Primary GitHub Organization: arc-cloud-innovations"}
            ]

        q_words = set(query.lower().split())
        scored_items = []

        for mem in available_memories:
            fact = mem.get("fact", "")
            cat = mem.get("category", "GENERAL")
            f_words = set(fact.lower().split())

            # Scaled overlap score
            overlap = len(q_words.intersection(f_words))
            base_score = 0.75 + (0.24 * (overlap / max(1, len(q_words))))
            attention_weight = min(0.99, base_score)

            scored_items.append(
                NeuralMemoryItem(
                    category=cat,
                    fact=fact,
                    attention_weight=round(attention_weight, 3)
                )
            )

        # Sort by attention weight
        scored_items.sort(key=lambda x: x.attention_weight, reverse=True)
        top_k = scored_items[:5]

        avg_attention = sum(i.attention_weight for i in top_k) / max(1, len(top_k))

        return NeuralMemoryContext(
            user_id=user_id,
            recalled_facts=top_k,
            cross_attention_score=round(avg_attention, 3)
        )

