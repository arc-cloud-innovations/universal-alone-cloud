"""
STONE 1.0 — Checkpoint Manager
==============================
Save, resume, and inspect model checkpoints.
"""

import os
import torch
from typing import Dict, Any, Optional
from stone.model import StoneModel, StoneConfig


class CheckpointManager:
    """Handles saving and loading full training state checkpoints."""

    @staticmethod
    def save_checkpoint(
        output_dir: str,
        step: int,
        model: StoneModel,
        optimizer: torch.optim.Optimizer,
        scheduler: Optional[Any] = None,
        loss: Optional[float] = None
    ):
        os.makedirs(output_dir, exist_ok=True)
        ckpt_path = os.path.join(output_dir, f"checkpoint_step_{step}.pt")
        latest_path = os.path.join(output_dir, "checkpoint_latest.pt")

        state = {
            "step": step,
            "config": model.config.to_dict(),
            "model_state": model.state_dict(),
            "optimizer_state": optimizer.state_dict(),
            "scheduler_state": scheduler.state_dict() if scheduler else None,
            "loss": loss
        }
        torch.save(state, ckpt_path)
        torch.save(state, latest_path)

    @staticmethod
    def load_checkpoint(
        checkpoint_path: str,
        model: StoneModel,
        optimizer: Optional[torch.optim.Optimizer] = None,
        scheduler: Optional[Any] = None,
        map_location: str = "cpu"
    ) -> int:
        state = torch.load(checkpoint_path, map_location=map_location)
        model.load_state_dict(state["model_state"])
        if optimizer and "optimizer_state" in state and state["optimizer_state"]:
            optimizer.load_state_dict(state["optimizer_state"])
        if scheduler and "scheduler_state" in state and state["scheduler_state"]:
            scheduler.load_state_dict(state["scheduler_state"])
        return state.get("step", 0)
