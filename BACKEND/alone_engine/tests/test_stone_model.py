import pytest
import torch
from stone.model import StoneConfig, StoneModel, StoneGenerator
from stone.tokenizer import StoneTokenizer


def test_stone_tokenizer_basic():
    tok = StoneTokenizer(vocab_size=1000)
    text = "Hello world! నమస్కారం https://stone.ai/search"
    ids = tok.encode(text)
    assert len(ids) > 0
    assert ids[0] == tok.bos_id
    assert ids[-1] == tok.eos_id

    decoded = tok.decode(ids)
    assert "Hello" in decoded
    assert "world" in decoded


def test_stone_tokenizer_batch():
    tok = StoneTokenizer(vocab_size=1000)
    batch = tok.batch_encode(["Hello", "How many employees in Google?"])
    assert "input_ids" in batch
    assert "attention_mask" in batch
    assert batch["input_ids"].shape[0] == 2


def test_stone_model_forward():
    config = StoneConfig(
        vocab_size=500,
        hidden_size=64,
        num_layers=2,
        num_attention_heads=4,
        intermediate_size=128,
        max_context_length=128
    )
    model = StoneModel(config)
    input_ids = torch.randint(0, 500, (2, 16))
    out = model(input_ids)
    assert out.logits.shape == (2, 16, 500)


def test_stone_model_loss():
    config = StoneConfig(
        vocab_size=500,
        hidden_size=64,
        num_layers=2,
        num_attention_heads=4,
        intermediate_size=128,
        max_context_length=128
    )
    model = StoneModel(config)
    input_ids = torch.randint(0, 500, (2, 16))
    labels = input_ids.clone()
    out = model(input_ids, labels=labels)
    assert out.loss is not None
    assert out.loss.item() > 0


def test_stone_generator():
    config = StoneConfig(
        vocab_size=500,
        hidden_size=64,
        num_layers=2,
        num_attention_heads=4,
        intermediate_size=128,
        max_context_length=128
    )
    model = StoneModel(config)
    generator = StoneGenerator(model)
    prompt = torch.tensor([[10, 20, 30]])
    res = generator.generate(prompt, max_new_tokens=5, temperature=0.0)
    assert res.shape == (1, 8)
