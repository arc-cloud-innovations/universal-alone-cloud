"""
STONE 1.0 — Core Foundation Model
=================================
Complete Decoder-Only Transformer architecture for Causal Language Modeling.
"""

import os
import torch
import torch.nn as nn
import torch.nn.functional as F
from dataclasses import dataclass
from typing import Optional, Dict, Any
from stone.model.config import StoneConfig
from stone.model.transformer import StoneTransformer
from stone.model.lm_head import StoneLMHead


@dataclass
class StoneModelOutput:
    logits: torch.Tensor
    loss: Optional[torch.Tensor] = None
    hidden_states: Optional[torch.Tensor] = None


class StoneModel(nn.Module):
    """STONE 1.0 Independent AI Foundation Model."""

    def __init__(self, config: StoneConfig):
        super().__init__()
        self.config = config
        self.transformer = StoneTransformer(config)
        self.lm_head = StoneLMHead(config)

        # Weight tying if configured
        if config.tie_word_embeddings:
            self.lm_head.linear.weight = self.transformer.embed_tokens.embedding.weight

    def forward(
        self,
        input_ids: torch.Tensor,
        attention_mask: Optional[torch.Tensor] = None,
        labels: Optional[torch.Tensor] = None,
        output_hidden_states: bool = False
    ) -> StoneModelOutput:
        hidden_states = self.transformer(input_ids, attention_mask=attention_mask)
        logits = self.lm_head(hidden_states)

        loss = None
        if labels is not None:
            # Shift so that tokens < n predict n
            shift_logits = logits[..., :-1, :].contiguous()
            shift_labels = labels[..., 1:].contiguous()
            loss = F.cross_entropy(
                shift_logits.view(-1, self.config.vocab_size),
                shift_labels.view(-1),
                ignore_index=-100
            )

        return StoneModelOutput(
            logits=logits,
            loss=loss,
            hidden_states=hidden_states if output_hidden_states else None
        )

    def get_num_params(self, non_embedding: bool = False) -> int:
        """Returns the total number of parameters in the model."""
        n_params = sum(p.numel() for p in self.parameters())
        if non_embedding:
            n_params -= self.transformer.embed_tokens.embedding.weight.numel()
        return n_params

    def save_pretrained(self, save_directory: str):
        """Saves model weights and configuration."""
        os.makedirs(save_directory, exist_ok=True)
        config_path = os.path.join(save_directory, "config.json")
        self.config.save(config_path)

        weights_path = os.path.join(save_directory, "stone_model.pt")
        torch.save(self.state_dict(), weights_path)

    @classmethod
    def from_pretrained(cls, save_directory: str, map_location: Optional[str] = None) -> "StoneModel":
        """Loads model weights and configuration from a directory."""
        config_path = os.path.join(save_directory, "config.json")
        config = StoneConfig.load(config_path)

        model = cls(config)
        weights_path = os.path.join(save_directory, "stone_model.pt")
        if os.path.exists(weights_path):
            state_dict = torch.load(weights_path, map_location=map_location or "cpu")
            model.load_state_dict(state_dict)
        return model
