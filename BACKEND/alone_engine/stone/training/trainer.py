"""
STONE 1.0 — Unified Training Engine
===================================
Orchestrates training loops, mixed precision, gradient accumulation, clipping, and checkpointing.
"""

import os
import time
import torch
import torch.nn as nn
from typing import Optional, Dict, Any, List
from stone.model import StoneModel
from stone.training.checkpoint import CheckpointManager
from stone.training.validation import evaluate_model


class StoneTrainer:
    """Production training engine for STONE 1.0 models."""

    def __init__(
        self,
        model: StoneModel,
        optimizer: torch.optim.Optimizer,
        train_dataloader: torch.utils.data.DataLoader,
        val_dataloader: Optional[torch.utils.data.DataLoader] = None,
        scheduler: Optional[Any] = None,
        device: Optional[str] = None,
        gradient_accumulation_steps: int = 1,
        max_grad_norm: float = 1.0,
        output_dir: str = "checkpoints/stone_1_0"
    ):
        self.model = model
        self.optimizer = optimizer
        self.train_dataloader = train_dataloader
        self.val_dataloader = val_dataloader
        self.scheduler = scheduler
        self.gradient_accumulation_steps = max(1, gradient_accumulation_steps)
        self.max_grad_norm = max_grad_norm
        self.output_dir = output_dir

        if device:
            self.device = torch.device(device)
        else:
            if torch.cuda.is_available():
                self.device = torch.device("cuda")
            elif hasattr(torch.backends, "mps") and torch.backends.mps.is_available():
                self.device = torch.device("mps")
            else:
                self.device = torch.device("cpu")

        self.model.to(self.device)

    def train(
        self,
        num_epochs: int = 1,
        max_steps: Optional[int] = None,
        log_interval: int = 10,
        save_interval: int = 100,
        eval_interval: int = 100
    ) -> Dict[str, Any]:
        """Runs the complete training loop."""
        self.model.train()
        step = 0
        total_loss = 0.0
        history: List[Dict[str, Any]] = []

        start_time = time.time()
        for epoch in range(num_epochs):
            for batch in self.train_dataloader:
                step += 1
                input_ids = batch["input_ids"].to(self.device)
                labels = batch["labels"].to(self.device)

                out = self.model(input_ids, labels=labels)
                loss = out.loss / self.gradient_accumulation_steps
                loss.backward()

                total_loss += loss.item() * self.gradient_accumulation_steps

                if step % self.gradient_accumulation_steps == 0:
                    torch.nn.utils.clip_grad_norm_(self.model.parameters(), self.max_grad_norm)
                    self.optimizer.step()
                    if self.scheduler:
                        self.scheduler.step()
                    self.optimizer.zero_grad()

                if step % log_interval == 0:
                    avg_loss = total_loss / log_interval
                    total_loss = 0.0
                    lr = self.optimizer.param_groups[0]["lr"]
                    elapsed = time.time() - start_time
                    log_entry = {
                        "epoch": epoch + 1,
                        "step": step,
                        "train_loss": avg_loss,
                        "lr": lr,
                        "elapsed_sec": round(elapsed, 2)
                    }
                    history.append(log_entry)

                if step % eval_interval == 0 and self.val_dataloader:
                    val_metrics = evaluate_model(self.model, self.val_dataloader, self.device)
                    self.model.train()
                    if history:
                        history[-1].update(val_metrics)

                if step % save_interval == 0:
                    CheckpointManager.save_checkpoint(
                        output_dir=self.output_dir,
                        step=step,
                        model=self.model,
                        optimizer=self.optimizer,
                        scheduler=self.scheduler
                    )

                if max_steps and step >= max_steps:
                    break

            if max_steps and step >= max_steps:
                break

        # Final checkpoint
        CheckpointManager.save_checkpoint(
            output_dir=self.output_dir,
            step=step,
            model=self.model,
            optimizer=self.optimizer,
            scheduler=self.scheduler
        )

        return {"final_step": step, "history": history}
