"""STONE 1.0 Language Model Evaluation.
Measures cross-entropy loss, perplexity, and token prediction accuracy.
"""

from typing import Dict, Any, List
import math
import torch
import torch.nn as nn
from stone.model.stone_model import StoneModel
from stone.tokenizer.stone_tokenizer import StoneTokenizer


class LanguageEvaluator:
    """Evaluates intrinsic language modeling capabilities on evaluation text corpora."""

    def __init__(self, model: StoneModel, tokenizer: StoneTokenizer, device: str = "cpu"):
        self.model = model.to(device)
        self.tokenizer = tokenizer
        self.device = device
        self.loss_fn = nn.CrossEntropyLoss()

    @torch.no_grad()
    def evaluate(self, texts: List[str]) -> Dict[str, float]:
        self.model.eval()
        total_loss = 0.0
        total_tokens = 0
        correct_tokens = 0

        for text in texts:
            token_ids = self.tokenizer.encode(text, add_bos=True, add_eos=True)
            if len(token_ids) < 2:
                continue

            input_ids = torch.tensor([token_ids[:-1]], dtype=torch.long, device=self.device)
            target_ids = torch.tensor([token_ids[1:]], dtype=torch.long, device=self.device)

            logits = self.model(input_ids)  # [1, seq_len, vocab_size]
            loss = self.loss_fn(logits.view(-1, logits.size(-1)), target_ids.view(-1))

            total_loss += loss.item() * target_ids.numel()
            total_tokens += target_ids.numel()

            predictions = logits.argmax(dim=-1)
            correct_tokens += (predictions == target_ids).sum().item()

        if total_tokens == 0:
            return {"loss": 0.0, "perplexity": 1.0, "accuracy": 0.0, "tokens": 0}

        avg_loss = total_loss / total_tokens
        perplexity = math.exp(min(avg_loss, 100.0))
        accuracy = correct_tokens / total_tokens

        return {
            "loss": round(avg_loss, 4),
            "perplexity": round(perplexity, 4),
            "accuracy": round(accuracy, 4),
            "tokens": total_tokens,
        }
