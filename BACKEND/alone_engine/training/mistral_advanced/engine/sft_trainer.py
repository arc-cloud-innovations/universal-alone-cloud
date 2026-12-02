"""ALONE Advanced SFT Trainer for Mistral.
Executes training with:
- Response-only cross-entropy loss masking
- Gradient accumulation and gradient norm clipping
- Cosine learning rate scheduling with linear warmup
- Validation loss calculation and best checkpoint saving
"""

import os
import math
import time
import json
import torch
from torch.utils.data import DataLoader, Dataset
from typing import Dict, Any, List
from .data_collator import AloneResponseDataCollator

class JsonlConversationDataset(Dataset):
    """Loads JSONL conversation records."""
    def __init__(self, file_paths: List[str]):
        self.samples = []
        for path in file_paths:
            if not os.path.exists(path):
                continue
            with open(path, "r", encoding="utf-8") as f:
                for line in f:
                    line = line.strip()
                    if line:
                        self.samples.append(json.loads(line))
        print(f"[Dataset] Loaded {len(self.samples)} samples from {file_paths}")

    def __len__(self) -> int:
        return len(self.samples)

    def __getitem__(self, idx: int) -> Dict[str, Any]:
        return self.samples[idx]

class AloneSFTTrainer:
    """Production SFT Trainer for ALONE Mistral fine-tuning."""

    def __init__(
        self,
        model: torch.nn.Module,
        tokenizer: Any,
        config: Dict[str, Any],
        device: torch.device
    ):
        self.model = model
        self.tokenizer = tokenizer
        self.config = config
        self.device = device
        self.train_cfg = config.get("training", {})

        self.output_dir = self.train_cfg.get("output_dir", "./checkpoints/sft_mistral_alone")
        os.makedirs(self.output_dir, exist_ok=True)

        self.batch_size = self.train_cfg.get("per_device_train_batch_size", 2)
        self.grad_accum_steps = self.train_cfg.get("gradient_accumulation_steps", 8)
        self.learning_rate = float(self.train_cfg.get("learning_rate", 2e-4))
        self.min_learning_rate = float(self.train_cfg.get("min_learning_rate", 1e-5))
        self.weight_decay = float(self.train_cfg.get("weight_decay", 0.01))
        self.max_grad_norm = float(self.train_cfg.get("max_grad_norm", 1.0))
        self.num_epochs = int(self.train_cfg.get("num_train_epochs", 3))
        self.warmup_ratio = float(self.train_cfg.get("warmup_ratio", 0.05))

        self.collator = AloneResponseDataCollator(
            tokenizer=tokenizer,
            max_seq_length=config.get("model", {}).get("max_seq_length", 4096)
        )

        # Setup Optimizer (only for trainable parameters)
        trainable_params = [p for p in self.model.parameters() if p.requires_grad]
        self.optimizer = torch.optim.AdamW(
            trainable_params,
            lr=self.learning_rate,
            weight_decay=self.weight_decay,
            betas=(0.9, 0.95),
            eps=1e-8
        )

    def _get_lr(self, step: int, total_steps: int) -> float:
        """Cosine annealing schedule with linear warmup."""
        warmup_steps = int(total_steps * self.warmup_ratio)
        if step < warmup_steps:
            return self.learning_rate * (step / max(1, warmup_steps))
        
        progress = (step - warmup_steps) / max(1, total_steps - warmup_steps)
        cosine_decay = 0.5 * (1.0 + math.cos(math.pi * progress))
        return self.min_learning_rate + (self.learning_rate - self.min_learning_rate) * cosine_decay

    def train(self, dataset: Dataset, val_dataset: Dataset = None):
        """Executes SFT training loop with telemetry."""
        train_loader = DataLoader(
            dataset,
            batch_size=self.batch_size,
            shuffle=True,
            collate_fn=self.collator
        )

        total_batches = len(train_loader) * self.num_epochs
        total_optimizer_steps = math.ceil(total_batches / self.grad_accum_steps)
        print(f"[SFTTrainer] Starting SFT training:")
        print(f"  Total samples: {len(dataset)}")
        print(f"  Epochs: {self.num_epochs}")
        print(f"  Batch size: {self.batch_size} (Effective batch size: {self.batch_size * self.grad_accum_steps})")
        print(f"  Total optimizer steps: {total_optimizer_steps}")

        global_step = 0
        current_step = 0
        accumulated_loss = 0.0
        best_val_loss = float("inf")

        self.model.train()
        start_time = time.time()

        for epoch in range(1, self.num_epochs + 1):
            epoch_loss = 0.0
            print(f"\n--- Epoch {epoch}/{self.num_epochs} ---")

            for batch_idx, batch in enumerate(train_loader):
                input_ids = batch["input_ids"].to(self.device)
                labels = batch["labels"].to(self.device)
                attention_mask = batch["attention_mask"].to(self.device)

                # Forward pass
                outputs = self.model(
                    input_ids=input_ids,
                    attention_mask=attention_mask,
                    labels=labels
                )
                loss = outputs.loss / self.grad_accum_steps
                loss.backward()

                accumulated_loss += loss.item() * self.grad_accum_steps
                epoch_loss += loss.item() * self.grad_accum_steps
                current_step += 1

                # Optimizer step on accumulation boundary
                if (batch_idx + 1) % self.grad_accum_steps == 0 or (batch_idx + 1) == len(train_loader):
                    # Gradient clipping
                    torch.nn.utils.clip_grad_norm_(
                        [p for p in self.model.parameters() if p.requires_grad],
                        self.max_grad_norm
                    )

                    # Update learning rate
                    lr = self._get_lr(global_step, total_optimizer_steps)
                    for param_group in self.optimizer.param_groups:
                        param_group["lr"] = lr

                    self.optimizer.step()
                    self.optimizer.zero_grad()
                    global_step += 1

                    if global_step % self.train_cfg.get("logging_steps", 10) == 0:
                        elapsed = time.time() - start_time
                        avg_step_loss = accumulated_loss / self.train_cfg.get("logging_steps", 10)
                        accumulated_loss = 0.0
                        print(f"  Step {global_step}/{total_optimizer_steps} | Loss: {avg_step_loss:.4f} | LR: {lr:.2e} | Elapsed: {elapsed:.1f}s")

            # Epoch validation
            avg_epoch_loss = epoch_loss / len(train_loader)
            print(f"Epoch {epoch} finished. Average training loss: {avg_epoch_loss:.4f}")

            if val_dataset:
                val_loss = self.evaluate(val_dataset)
                print(f"Validation loss: {val_loss:.4f}")
                if val_loss < best_val_loss:
                    best_val_loss = val_loss
                    self.save_checkpoint(f"{self.output_dir}/checkpoint-best")

            self.save_checkpoint(f"{self.output_dir}/checkpoint-epoch-{epoch}")

        print(f"\n[SFTTrainer] SFT training completed successfully in {time.time() - start_time:.1f}s!")

    def evaluate(self, val_dataset: Dataset) -> float:
        """Computes evaluation loss on validation dataset."""
        val_loader = DataLoader(
            val_dataset,
            batch_size=self.batch_size,
            shuffle=False,
            collate_fn=self.collator
        )
        self.model.eval()
        total_loss = 0.0

        with torch.no_grad():
            for batch in val_loader:
                input_ids = batch["input_ids"].to(self.device)
                labels = batch["labels"].to(self.device)
                attention_mask = batch["attention_mask"].to(self.device)

                outputs = self.model(
                    input_ids=input_ids,
                    attention_mask=attention_mask,
                    labels=labels
                )
                total_loss += outputs.loss.item()

        self.model.train()
        return total_loss / max(1, len(val_loader))

    def save_checkpoint(self, path: str):
        """Saves model weights, adapter configuration, and tokenizer."""
        os.makedirs(path, exist_ok=True)
        # Check if model has save_pretrained (Hugging Face / PEFT)
        if hasattr(self.model, "save_pretrained"):
            self.model.save_pretrained(path)
        else:
            torch.save(self.model.state_dict(), os.path.join(path, "adapter_model.pt"))

        if hasattr(self.tokenizer, "save_pretrained"):
            self.tokenizer.save_pretrained(path)

        with open(os.path.join(path, "alone_sft_config.json"), "w", encoding="utf-8") as f:
            json.dump(self.config, f, indent=2)

        print(f"[SFTTrainer] Checkpoint saved -> {path}")

