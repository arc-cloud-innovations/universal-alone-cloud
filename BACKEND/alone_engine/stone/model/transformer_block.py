"""
STONE 1.0 — Transformer Block
==============================
Pre-normalized Transformer decoder block with residual connections.
"""

import torch
import torch.nn as nn
from typing import Optional
from stone.model.normalization import StoneRMSNorm
from stone.model.attention import StoneCausalAttention
from stone.model.feed_forward import StoneFeedForward
from stone.model.config import StoneConfig


class StoneTransformerBlock(nn.Module):
    """A single decoder layer block for Stone 1.0."""

    def __init__(self, config: StoneConfig):
        super().__init__()
        self.config = config
        self.attention_norm = StoneRMSNorm(config.hidden_size, eps=config.rms_norm_eps)
        self.attention = StoneCausalAttention(
            hidden_size=config.hidden_size,
            num_attention_heads=config.num_attention_heads,
            dropout=config.dropout,
            max_context_length=config.max_context_length,
            initializer_range=config.initializer_range
        )
        self.ffn_norm = StoneRMSNorm(config.hidden_size, eps=config.rms_norm_eps)
        self.feed_forward = StoneFeedForward(
            hidden_size=config.hidden_size,
            intermediate_size=config.intermediate_size,
            dropout=config.dropout,
            initializer_range=config.initializer_range
        )

    def forward(
        self,
        x: torch.Tensor,
        freqs_cis: Optional[torch.Tensor] = None,
        attention_mask: Optional[torch.Tensor] = None
    ) -> torch.Tensor:
        # Pre-norm Self-Attention with residual connection
        normed_attn = self.attention_norm(x)
        attn_out = self.attention(normed_attn, freqs_cis=freqs_cis, attention_mask=attention_mask)
        h = x + attn_out

        # Pre-norm SwiGLU Feed-Forward with residual connection
        normed_ffn = self.ffn_norm(h)
        ffn_out = self.feed_forward(normed_ffn)
        out = h + ffn_out
        return out
