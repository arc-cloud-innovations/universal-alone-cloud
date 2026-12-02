"""
STONE 1.0 — DataLoader
======================
Batching and DataLoader creation for training.
"""

from torch.utils.data import DataLoader
from stone.training.dataset import StoneDataset


def create_dataloader(
    dataset: StoneDataset,
    batch_size: int = 4,
    shuffle: bool = True,
    num_workers: int = 0
) -> DataLoader:
    """Creates a standard DataLoader for StoneDataset."""
    return DataLoader(
        dataset,
        batch_size=batch_size,
        shuffle=shuffle,
        num_workers=num_workers,
        pin_memory=False
    )
