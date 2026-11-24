"""
STONE 1.0 — Embeddings & Positional Representations
===================================================
Token embeddings and Rotary Positional Embeddings (RoPE).
"""

import math
import torch
import torch.nn as nn
from typing import Tuple


def precompute_freqs_cis(dim: int, max_seq_len: int, theta: float = 10000.0) -> torch.Tensor:
    """Precomputes frequency tensor for complex rotary positional embeddings."""
    freqs = 1.0 / (theta ** (torch.arange(0, dim, 2)[: (dim // 2)].float() / dim))
    t = torch.arange(max_seq_len, device=freqs.device, dtype=torch.float32)
    freqs = torch.outer(t, freqs)
    freqs_cis = torch.polar(torch.ones_like(freqs), freqs)  # complex64
    return freqs_cis


def apply_rotary_emb(
    xq: torch.Tensor,
    xk: torch.Tensor,
    freqs_cis: torch.Tensor
) -> Tuple[torch.Tensor, torch.Tensor]:
    """Applies rotary positional embeddings to query and key states."""
    # xq shape: [batch, num_heads, seq_len, head_dim]
    xq_ = torch.view_as_complex(xq.float().reshape(*xq.shape[:-1], -1, 2))
    xk_ = torch.view_as_complex(xk.float().reshape(*xk.shape[:-1], -1, 2))

    # freqs_cis shape: [seq_len, head_dim // 2]
    # Reshape for broadcasting: [1, 1, seq_len, head_dim // 2]
    seq_len = xq.shape[2]
    freqs = freqs_cis[:seq_len].unsqueeze(0).unsqueeze(0)

    xq_out = torch.view_as_real(xq_ * freqs).flatten(3)
    xk_out = torch.view_as_real(xk_ * freqs).flatten(3)
    return xq_out.type_as(xq), xk_out.type_as(xk)


class StoneTokenEmbedding(nn.Module):
    """Token representation embedding layer for Stone 1.0."""

    def __init__(self, vocab_size: int, hidden_size: int, initializer_range: float = 0.02):
        super().__init__()
        self.embedding = nn.Embedding(vocab_size, hidden_size)
        nn.init.normal_(self.embedding.weight, mean=0.0, std=initializer_range)

    def forward(self, input_ids: torch.Tensor) -> torch.Tensor:
        return self.embedding(input_ids)
