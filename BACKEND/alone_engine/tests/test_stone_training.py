import os
import shutil
import pytest
import torch
from stone.model import StoneConfig, StoneModel
from stone.tokenizer import StoneTokenizer
from stone.training import (
    StoneDataset,
    create_dataloader,
    configure_optimizers,
    StoneTrainer,
    CheckpointManager
)


def test_stone_training_loop(tmp_path):
    tokenizer = StoneTokenizer(vocab_size=300)
    texts = [
        "Stone is an independent search and research intelligence model.",
        "It provides evidence verification, citation tracking, and reasoning.",
        "Telugu: నమస్కారం స్టోన్ పరిశోధన ఇంజిన్."
    ]
    dataset = StoneDataset.from_texts(texts, tokenizer, context_length=16)
    dataloader = create_dataloader(dataset, batch_size=2, shuffle=False)

    config = StoneConfig(
        vocab_size=300,
        hidden_size=32,
        num_layers=2,
        num_attention_heads=2,
        intermediate_size=64,
        max_context_length=32
    )
    model = StoneModel(config)
    optimizer = configure_optimizers(model, learning_rate=1e-3)

    out_dir = str(tmp_path / "checkpoints")
    trainer = StoneTrainer(
        model=model,
        optimizer=optimizer,
        train_dataloader=dataloader,
        output_dir=out_dir
    )

    res = trainer.train(num_epochs=2, log_interval=1)
    assert res["final_step"] > 0

    # Verify checkpoint saved and loaded
    ckpt_file = os.path.join(out_dir, "checkpoint_latest.pt")
    assert os.path.exists(ckpt_file)

    loaded_model = StoneModel(config)
    step = CheckpointManager.load_checkpoint(ckpt_file, loaded_model)
    assert step == res["final_step"]
