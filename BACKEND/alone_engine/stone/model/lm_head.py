"""
STONE 1.0 — Language Modeling Head
==================================
Linear vocabulary projection for next-token prediction and autoregressive language modeling.
"""

import torch
import torch.nn as nn
from stone.model.config import StoneConfig


class StoneLMHead(nn.Module):
    """Language Modeling Head projecting hidden states to vocabulary logits."""

    def __init__(self, config: StoneConfig):
        super().__init__()
        self.config = config
        self.linear = nn.Linear(config.hidden_size, config.vocab_size, bias=False)
        nn.init.normal_(self.linear.weight, mean=0.0, std=config.initializer_range)

    def forward(self, hidden_states: torch.Tensor) -> torch.Tensor:
        return self.linear(hidden_states)
