"""REGRESSION TESTS for ALONE Model 1 — General Intelligence (Basic Level).
Verifies numerical determinism, repetitive execution consistency, and memory stability.
"""

import pytest
from model_1.general_intelligence.core import Model1GeneralIntelligence


@pytest.fixture
def engine():
    return Model1GeneralIntelligence()


def test_repeated_arithmetic_consistency(engine):
    """Ensure identical mathematical prompts yield identical results deterministically."""
    results = [engine.process("Calculate 750 * 12") for _ in range(5)]
    first_res = results[0].content
    for r in results[1:]:
        assert r.content == first_res, "Deterministic calculation must not drift across iterations"
        assert "9000" in r.content


def test_context_window_sliding_limit(engine):
    """Ensure conversation history does not exceed memory limits across extensive turns."""
    conv_id = "test_reg_sliding"
    for i in range(25):
        engine.process(f"Message number {i}", conversation_id=conv_id)

    history = engine.history_store.get_history(conv_id, max_turns=5)
    assert len(history) == 5
    assert "Message number 24" in history[-1].user_message

