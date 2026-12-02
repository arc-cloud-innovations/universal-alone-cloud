"""
STONE 1.0 — Feed-Forward Network
================================
SwiGLU (Swish Gated Linear Unit) Feed-Forward Network for STONE 1.0.
"""

import torch
import torch.nn as nn
import torch.nn.functional as F


class StoneFeedForward(nn.Module):
    """SwiGLU Feed-Forward Network for Stone 1.0."""

    def __init__(
        self,
        hidden_size: int,
        intermediate_size: int,
        dropout: float = 0.0,
        initializer_range: float = 0.02
    ):
        super().__init__()
        self.gate_proj = nn.Linear(hidden_size, intermediate_size, bias=False)
        self.up_proj = nn.Linear(hidden_size, intermediate_size, bias=False)
        self.down_proj = nn.Linear(intermediate_size, hidden_size, bias=False)
        self.dropout = nn.Dropout(dropout) if dropout > 0.0 else nn.Identity()

        for proj in [self.gate_proj, self.up_proj, self.down_proj]:
            nn.init.normal_(proj.weight, mean=0.0, std=initializer_range)

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        # SwiGLU: down_proj(SiLU(gate_proj(x)) * up_proj(x))
        swish_gate = F.silu(self.gate_proj(x))
        activated = swish_gate * self.up_proj(x)
        output = self.down_proj(activated)
        return self.dropout(output)
