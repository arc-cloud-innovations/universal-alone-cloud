"""
STONE 1.0 — Normalization Layers
================================
RMSNorm (Root Mean Square Normalization) for stable Transformer representation.
"""

import torch
import torch.nn as nn


class StoneRMSNorm(nn.Module):
    """Root Mean Square Layer Normalization for STONE 1.0."""

    def __init__(self, dim: int, eps: float = 1e-6):
        super().__init__()
        self.eps = eps
        self.weight = nn.Parameter(torch.ones(dim))

    def _norm(self, x: torch.Tensor) -> torch.Tensor:
        return x * torch.rsqrt(x.pow(2).mean(-1, keepdim=True) + self.eps)

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        output = self._norm(x.float()).type_as(x)
        return output * self.weight
