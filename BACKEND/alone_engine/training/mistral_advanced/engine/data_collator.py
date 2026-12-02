"""ALONE Data Collator for Mistral SFT.
Applies causal language modeling loss masking:
- Tokens belonging to system context and user queries are masked with IGNORE_INDEX (-100).
- Backpropagation occurs exclusively over <thought>, tool calls, and assistant responses.
"""

import torch
from typing import List, Dict, Any
from .chat_template import AloneChatTemplate

IGNORE_INDEX = -100

class AloneResponseDataCollator:
    """Collates and dynamically pads batches, applying prompt loss masking."""

    def __init__(self, tokenizer: Any, max_seq_length: int = 4096, pad_to_multiple_of: int = 8):
        self.tokenizer = tokenizer
        self.max_seq_length = max_seq_length
        self.pad_to_multiple_of = pad_to_multiple_of

        # Ensure pad token exists
        if self.tokenizer.pad_token_id is None:
            self.tokenizer.pad_token_id = self.tokenizer.eos_token_id

    def __call__(self, batch: List[Dict[str, Any]]) -> Dict[str, torch.Tensor]:
        input_ids_list = []
        labels_list = []
        attention_mask_list = []

        for item in batch:
            messages = item["messages"]
            prompt_str, response_str = AloneChatTemplate.split_prompt_and_response(messages)

            # Tokenize prompt and response separately to locate exact boundary
            prompt_ids = self.tokenizer.encode(prompt_str, add_special_tokens=False)
            response_ids = self.tokenizer.encode(response_str, add_special_tokens=False)

            combined_ids = prompt_ids + response_ids
            if len(combined_ids) > self.max_seq_length:
                # Truncate prompt from the left if overly long, preserving assistant response
                overflow = len(combined_ids) - self.max_seq_length
                prompt_ids = prompt_ids[overflow:]
                combined_ids = prompt_ids + response_ids

            # Labels: mask prompt tokens with IGNORE_INDEX (-100)
            labels = [IGNORE_INDEX] * len(prompt_ids) + list(response_ids)
            attention_mask = [1] * len(combined_ids)

            input_ids_list.append(torch.tensor(combined_ids, dtype=torch.long))
            labels_list.append(torch.tensor(labels, dtype=torch.long))
            attention_mask_list.append(torch.tensor(attention_mask, dtype=torch.long))

        # Dynamic batch padding
        max_len = max(ids.size(0) for ids in input_ids_list)
        if self.pad_to_multiple_of > 0 and (max_len % self.pad_to_multiple_of) != 0:
            max_len = ((max_len // self.pad_to_multiple_of) + 1) * self.pad_to_multiple_of

        padded_input_ids = []
        padded_labels = []
        padded_attention_mask = []

        for ids, lbl, mask in zip(input_ids_list, labels_list, attention_mask_list):
            pad_len = max_len - ids.size(0)
            if pad_len > 0:
                # Right padding for causal LM with attention masking
                padded_ids = torch.cat([ids, torch.full((pad_len,), self.tokenizer.pad_token_id, dtype=torch.long)])
                padded_lbl = torch.cat([lbl, torch.full((pad_len,), IGNORE_INDEX, dtype=torch.long)])
                padded_msk = torch.cat([mask, torch.zeros(pad_len, dtype=torch.long)])
            else:
                padded_ids = ids
                padded_lbl = lbl
                padded_msk = mask

            padded_input_ids.append(padded_ids)
            padded_labels.append(padded_lbl)
            padded_attention_mask.append(padded_msk)

        return {
            "input_ids": torch.stack(padded_input_ids),
            "labels": torch.stack(padded_labels),
            "attention_mask": torch.stack(padded_attention_mask)
        }

