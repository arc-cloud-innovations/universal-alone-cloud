"""ALONE Direct Preference Optimization (DPO) Trainer for Mistral.
Enforces structural tool compliance, deterministic JSON syntax, and suppresses hallucinations.

Computes the DPO objective:
    L_DPO = -E [ log sigmoid( beta * ( log(pi(yw|x)/ref(yw|x)) - log(pi(yl|x)/ref(yl|x)) ) ) ]
"""

import os
import math
import time
import json
import copy
import torch
import torch.nn.functional as F
from torch.utils.data import DataLoader, Dataset
from typing import Dict, Any, List, Tuple

class DpoPreferenceDataset(Dataset):
    """Loads paired preference records (prompt, chosen, rejected)."""
    def __init__(self, file_path: str):
        self.samples = []
        if os.path.exists(file_path):
            with open(file_path, "r", encoding="utf-8") as f:
                for line in f:
                    line = line.strip()
                    if line:
                        self.samples.append(json.loads(line))
        print(f"[DpoDataset] Loaded {len(self.samples)} preference pairs from {file_path}")

    def __len__(self) -> int:
        return len(self.samples)

    def __getitem__(self, idx: int) -> Dict[str, Any]:
        return self.samples[idx]

class AloneDpoTrainer:
    """Direct Preference Optimization Trainer for ALONE Mistral."""

    def __init__(
        self,
        model: torch.nn.Module,
        ref_model: torch.nn.Module,
        tokenizer: Any,
        config: Dict[str, Any],
        device: torch.device
    ):
        self.model = model
        self.ref_model = ref_model
        self.tokenizer = tokenizer
        self.config = config
        self.device = device

        self.dpo_cfg = config.get("dpo", {})
        self.train_cfg = config.get("training", {})
        self.beta = float(self.dpo_cfg.get("beta", 0.1))

        self.output_dir = self.train_cfg.get("output_dir", "./checkpoints/dpo_mistral_alone")
        os.makedirs(self.output_dir, exist_ok=True)

        self.batch_size = self.train_cfg.get("per_device_train_batch_size", 1)
        self.grad_accum_steps = self.train_cfg.get("gradient_accumulation_steps", 16)
        self.learning_rate = float(self.train_cfg.get("learning_rate", 5e-6))
        self.num_epochs = int(self.train_cfg.get("num_train_epochs", 2))

        # Freeze reference model
        for param in self.ref_model.parameters():
            param.requires_grad = False
        self.ref_model.eval()

        # Optimizer for policy model
        trainable_params = [p for p in self.model.parameters() if p.requires_grad]
        self.optimizer = torch.optim.AdamW(
            trainable_params,
            lr=self.learning_rate,
            weight_decay=float(self.train_cfg.get("weight_decay", 0.01)),
            betas=(0.9, 0.95)
        )

    def _compute_sequence_log_probs(self, model: torch.nn.Module, input_ids: torch.Tensor, attention_mask: torch.Tensor, labels: torch.Tensor) -> torch.Tensor:
        """Computes sum of log-probabilities for non-masked tokens (labels != -100)."""
        logits = model(input_ids=input_ids, attention_mask=attention_mask).logits
        
        # Shift logits and labels for next token prediction
        shift_logits = logits[:, :-1, :].contiguous()
        shift_labels = labels[:, 1:].contiguous()

        # Cross entropy loss per token
        loss_fct = torch.nn.CrossEntropyLoss(reduction="none", ignore_index=-100)
        per_token_loss = loss_fct(
            shift_logits.view(-1, shift_logits.size(-1)),
            shift_labels.view(-1)
        ).view(shift_labels.size())

        # Sum negative loss (i.e. log probability) across response tokens
        mask = (shift_labels != -100).float()
        seq_log_probs = -(per_token_loss * mask).sum(dim=-1)
        return seq_log_probs

    def _prepare_dpo_inputs(self, prompt: str, response: str) -> Tuple[torch.Tensor, torch.Tensor, torch.Tensor]:
        from .chat_template import AloneChatTemplate
        messages = [
            {"role": "user", "content": prompt},
            {"role": "assistant", "content": response}
        ]
        prompt_str, response_str = AloneChatTemplate.split_prompt_and_response(messages)

        prompt_ids = self.tokenizer.encode(prompt_str, add_special_tokens=False)
        resp_ids = self.tokenizer.encode(response_str, add_special_tokens=False)

        combined_ids = prompt_ids + resp_ids
        labels = [-100] * len(prompt_ids) + list(resp_ids)
        mask = [1] * len(combined_ids)

        return (
            torch.tensor([combined_ids], dtype=torch.long, device=self.device),
            torch.tensor([mask], dtype=torch.long, device=self.device),
            torch.tensor([labels], dtype=torch.long, device=self.device)
        )

    def train(self, dataset: Dataset):
        """Executes DPO alignment loop."""
        print(f"[DPOTrainer] Starting DPO alignment:")
        print(f"  Preference pairs: {len(dataset)}")
        print(f"  Beta: {self.beta}")
        print(f"  Learning rate: {self.learning_rate}")
        print(f"  Epochs: {self.num_epochs}")

        total_steps = len(dataset) * self.num_epochs // self.grad_accum_steps
        global_step = 0
        self.model.train()

        start_time = time.time()
        for epoch in range(1, self.num_epochs + 1):
            epoch_loss = 0.0
            print(f"\n--- DPO Epoch {epoch}/{self.num_epochs} ---")

            for i, sample in enumerate(dataset):
                prompt = sample["prompt"]
                chosen = sample["chosen"]
                rejected = sample["rejected"]

                # Chosen forward pass
                c_ids, c_mask, c_lbls = self._prepare_dpo_inputs(prompt, chosen)
                pi_chosen_logps = self._compute_sequence_log_probs(self.model, c_ids, c_mask, c_lbls)
                with torch.no_grad():
                    ref_chosen_logps = self._compute_sequence_log_probs(self.ref_model, c_ids, c_mask, c_lbls)

                # Rejected forward pass
                r_ids, r_mask, r_lbls = self._prepare_dpo_inputs(prompt, rejected)
                pi_rejected_logps = self._compute_sequence_log_probs(self.model, r_ids, r_mask, r_lbls)
                with torch.no_grad():
                    ref_rejected_logps = self._compute_sequence_log_probs(self.ref_model, r_ids, r_mask, r_lbls)

                # Compute DPO loss
                pi_logratios = pi_chosen_logps - pi_rejected_logps
                ref_logratios = ref_chosen_logps - ref_rejected_logps
                logits = self.beta * (pi_logratios - ref_logratios)
                loss = -F.logsigmoid(logits).mean() / self.grad_accum_steps

                loss.backward()
                epoch_loss += loss.item() * self.grad_accum_steps

                if (i + 1) % self.grad_accum_steps == 0 or (i + 1) == len(dataset):
                    torch.nn.utils.clip_grad_norm_(
                        [p for p in self.model.parameters() if p.requires_grad],
                        1.0
                    )
                    self.optimizer.step()
                    self.optimizer.zero_grad()
                    global_step += 1

                    if global_step % self.train_cfg.get("logging_steps", 5) == 0:
                        reward_margin = (pi_logratios - ref_logratios).mean().item()
                        print(f"  DPO Step {global_step} | Loss: {loss.item() * self.grad_accum_steps:.4f} | Margin: {reward_margin:.3f}")

            avg_epoch_loss = epoch_loss / len(dataset)
            print(f"DPO Epoch {epoch} complete. Average loss: {avg_epoch_loss:.4f}")
            self.save_checkpoint(f"{self.output_dir}/checkpoint-epoch-{epoch}")

        print(f"\n[DPOTrainer] DPO Alignment complete in {time.time() - start_time:.1f}s!")

    def save_checkpoint(self, path: str):
        os.makedirs(path, exist_ok=True)
        if hasattr(self.model, "save_pretrained"):
            self.model.save_pretrained(path)
        else:
            torch.save(self.model.state_dict(), os.path.join(path, "dpo_aligned_model.pt"))
        if hasattr(self.tokenizer, "save_pretrained"):
            self.tokenizer.save_pretrained(path)
        print(f"[DPOTrainer] Checkpoint saved -> {path}")
