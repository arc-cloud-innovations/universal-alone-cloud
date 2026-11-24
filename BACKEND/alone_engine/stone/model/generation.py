"""
STONE 1.0 — Autoregressive Generation
=====================================
Decoding strategies including greedy sampling, temperature scaling, top-k/top-p filtering,
and repetition penalty for Stone 1.0.
"""

import torch
import torch.nn.functional as F
from typing import List, Optional
from stone.model.stone_model import StoneModel


class StoneGenerator:
    """Autoregressive text generation engine for Stone 1.0."""

    def __init__(self, model: StoneModel):
        self.model = model

    @torch.no_grad()
    def generate(
        self,
        input_ids: torch.Tensor,
        max_new_tokens: int = 128,
        temperature: float = 0.7,
        top_k: int = 50,
        top_p: float = 0.9,
        repetition_penalty: float = 1.1,
        eos_token_id: Optional[int] = 1,
        pad_token_id: Optional[int] = 2,
    ) -> torch.Tensor:
        """Autoregressively generates continuation tokens for the prompt."""
        self.model.eval()
        curr_ids = input_ids.clone()
        device = input_ids.device

        for _ in range(max_new_tokens):
            # Crop to context window if exceeded
            if curr_ids.shape[1] > self.model.config.max_context_length:
                curr_ids = curr_ids[:, -self.model.config.max_context_length:]

            output = self.model(curr_ids)
            next_token_logits = output.logits[:, -1, :].clone()

            # Apply repetition penalty
            if repetition_penalty != 1.0:
                for batch_idx in range(curr_ids.shape[0]):
                    for token_id in set(curr_ids[batch_idx].tolist()):
                        if next_token_logits[batch_idx, token_id] > 0:
                            next_token_logits[batch_idx, token_id] /= repetition_penalty
                        else:
                            next_token_logits[batch_idx, token_id] *= repetition_penalty

            # Greedy or temperature sampling
            if temperature == 0.0:
                next_token = torch.argmax(next_token_logits, dim=-1, keepdim=True)
            else:
                next_token_logits = next_token_logits / max(temperature, 1e-5)

                # Top-k filtering
                if top_k > 0:
                    indices_to_remove = next_token_logits < torch.topk(next_token_logits, min(top_k, next_token_logits.size(-1)))[0][..., -1, None]
                    next_token_logits[indices_to_remove] = float('-inf')

                # Top-p (nucleus) filtering
                if 0.0 < top_p < 1.0:
                    sorted_logits, sorted_indices = torch.sort(next_token_logits, descending=True)
                    cumulative_probs = torch.cumsum(F.softmax(sorted_logits, dim=-1), dim=-1)
                    sorted_indices_to_remove = cumulative_probs > top_p
                    # Shift to keep first token above threshold
                    sorted_indices_to_remove[..., 1:] = sorted_indices_to_remove[..., :-1].clone()
                    sorted_indices_to_remove[..., 0] = 0
                    indices_to_remove = sorted_indices_to_remove.scatter(1, sorted_indices, sorted_indices_to_remove)
                    next_token_logits[indices_to_remove] = float('-inf')

                probs = F.softmax(next_token_logits, dim=-1)
                next_token = torch.multinomial(probs, num_samples=1)

            curr_ids = torch.cat([curr_ids, next_token], dim=-1)

            # Check if all sequences in batch reached EOS
            if eos_token_id is not None and (next_token == eos_token_id).all():
                break

        return curr_ids
