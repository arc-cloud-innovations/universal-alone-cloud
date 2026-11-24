"""
STONE 1.0 — Training Dataset
============================
PyTorch Dataset for chunked token sequences.
"""

import torch
from torch.utils.data import Dataset
from typing import List, Union
from stone.tokenizer import StoneTokenizer


class StoneDataset(Dataset):
    """Dataset serving fixed-context tokenized chunks for causal language modeling."""

    def __init__(self, token_ids: List[int], context_length: int = 512):
        self.context_length = context_length
        self.data = torch.tensor(token_ids, dtype=torch.long)
        self.num_samples = max(0, len(self.data) - context_length)

    def __len__(self) -> int:
        return self.num_samples

    def __getitem__(self, idx: int):
        chunk = self.data[idx: idx + self.context_length + 1]
        x = chunk[:-1]
        y = chunk[1:]
        return {"input_ids": x, "labels": y}

    @classmethod
    def from_texts(cls, texts: List[str], tokenizer: StoneTokenizer, context_length: int = 512) -> "StoneDataset":
        all_tokens = []
        for text in texts:
            all_tokens.extend(tokenizer.encode(text, add_special_tokens=True))
        return cls(all_tokens, context_length=context_length)
