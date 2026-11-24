"""
STONE 1.0 — Validation & Evaluation
===================================
Computes validation loss and perplexity on unseen evaluation data.
"""

import math
import torch
import torch.nn as nn
from torch.utils.data import DataLoader
from typing import Dict, Any


def evaluate_model(model: nn.Module, dataloader: DataLoader, device: torch.device) -> Dict[str, float]:
    """Evaluates cross-entropy loss and perplexity on the validation dataset."""
    model.eval()
    total_loss = 0.0
    total_tokens = 0

    with torch.no_grad():
        for batch in dataloader:
            input_ids = batch["input_ids"].to(device)
            labels = batch["labels"].to(device)
            out = model(input_ids, labels=labels)
            loss = out.loss

            num_tokens = (labels != -100).sum().item()
            total_loss += loss.item() * num_tokens
            total_tokens += num_tokens

    avg_loss = total_loss / max(1, total_tokens)
    perplexity = math.exp(min(avg_loss, 20.0))  # Cap to prevent math overflow

    return {
        "val_loss": avg_loss,
        "perplexity": perplexity
    }
