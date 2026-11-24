"""
STONE 1.0 — Transformer Backbone
=================================
Stack of decoder blocks with input embeddings and output normalization.
"""

import torch
import torch.nn as nn
from typing import Optional
from stone.model.config import StoneConfig
from stone.model.embeddings import StoneTokenEmbedding, precompute_freqs_cis
from stone.model.normalization import StoneRMSNorm
from stone.model.transformer_block import StoneTransformerBlock


class StoneTransformer(nn.Module):
    """The core decoder-only transformer stack for Stone 1.0."""

    def __init__(self, config: StoneConfig):
        super().__init__()
        self.config = config
        self.embed_tokens = StoneTokenEmbedding(
            vocab_size=config.vocab_size,
            hidden_size=config.hidden_size,
            initializer_range=config.initializer_range
        )
        self.layers = nn.ModuleList([
            StoneTransformerBlock(config) for _ in range(config.num_layers)
        ])
        self.norm = StoneRMSNorm(config.hidden_size, eps=config.rms_norm_eps)

        # Precompute RoPE frequencies buffer
        if config.use_rope:
            freqs_cis = precompute_freqs_cis(
                dim=config.head_dim,
                max_seq_len=config.max_context_length,
                theta=config.rope_theta
            )
            self.register_buffer("freqs_cis", freqs_cis, persistent=False)
        else:
            self.freqs_cis = None

    def forward(
        self,
        input_ids: torch.Tensor,
        attention_mask: Optional[torch.Tensor] = None
    ) -> torch.Tensor:
        batch_size, seq_len = input_ids.shape
        x = self.embed_tokens(input_ids)

        freqs = None
        if self.freqs_cis is not None:
            freqs = self.freqs_cis[:seq_len]

        for layer in self.layers:
            x = layer(x, freqs_cis=freqs, attention_mask=attention_mask)

        return self.norm(x)
