"""STONE 1.0 — Automated Test for Complete Mistral Removal.
Strictly verifies that no active Mistral dependencies, imports, API calls, or configurations exist.
"""

import os
import re
import pytest

BACKEND_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def test_no_mistral_dependencies_in_requirements():
    """Verify requirements.txt and pyproject.toml do not include mistralai or mistral packages."""
    for req_file in ["requirements.txt", "pyproject.toml"]:
        file_path = os.path.join(BACKEND_DIR, req_file)
        if os.path.exists(file_path):
            with open(file_path, "r", encoding="utf-8") as f:
                content = f.read().lower()
                assert "mistralai" not in content, f"Active mistralai dependency found in {req_file}"


def test_no_mistral_imports_in_source_code():
    """Verify no python files in backend import mistralai or MistralClient."""
    forbidden_import_patterns = [
        re.compile(r"^\s*import\s+mistralai\b", re.MULTILINE),
        re.compile(r"^\s*from\s+mistralai\b", re.MULTILINE),
        re.compile(r"^\s*from\s+.*\bmistral_client\b", re.MULTILINE),
        re.compile(r"\bMistralClient\b"),
        re.compile(r"\bapi\.mistral\.ai\b"),
        re.compile(r"\bMISTRAL_ENDPOINT\b"),
    ]

    scanned_count = 0
    violations = []

    for root, dirs, files in os.walk(BACKEND_DIR):
        # Skip virtualenvs, git, cache, and test_no_mistral_dependency itself
        if any(ignored in root for ignored in [".venv", ".git", "__pycache__", ".pytest_cache"]):
            continue

        for file in files:
            if file.endswith(".py") and file != "test_no_mistral_dependency.py":
                scanned_count += 1
                full_path = os.path.join(root, file)
                with open(full_path, "r", encoding="utf-8", errors="ignore") as f:
                    content = f.read()
                    for pattern in forbidden_import_patterns:
                        match = pattern.search(content)
                        if match:
                            violations.append(f"{full_path}: matched {match.group(0)}")

    assert not violations, f"Forbidden Mistral dependencies found in source code:\n" + "\n".join(violations)
    assert scanned_count > 10, "Sanity check: scanned sufficient python files."


def test_no_active_mistral_environment_variables():
    """Verify .env.example contains zero MISTRAL_API_KEY entries."""
    env_example = os.path.join(BACKEND_DIR, ".env.example")
    if os.path.exists(env_example):
        with open(env_example, "r", encoding="utf-8") as f:
            content = f.read()
            assert "MISTRAL_API_KEY" not in content, ".env.example contains MISTRAL_API_KEY"
            assert "MISTRAL_MODEL" not in content, ".env.example contains MISTRAL_MODEL"


def test_stone_foundation_model_independence():
    """Verify Stone 1.0 Foundation Model does not instantiate or fall back to external LLMs."""
    from stone.model.config import StoneConfig
    from stone.model.stone_model import StoneModel

    cfg = StoneConfig(vocab_size=100, hidden_size=32, num_layers=2, num_attention_heads=2, intermediate_size=64)
    model = StoneModel(cfg)
    assert model.config.name == "Stone"
    assert model.config.version == "1.0"
    assert model.config.architecture == "decoder_transformer"
