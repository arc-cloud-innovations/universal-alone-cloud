"""REASONING TESTS for ALONE Model 1 — General Intelligence (Basic Level).
Implements the 10 mandated reasoning test cases:
1. Simple addition.
2. Simple subtraction.
3. Multiplication.
4. Division.
5. Percentage calculation.
6. Basic logical problem.
7. Cause-and-effect question.
8. Simple comparison.
9. Multi-part problem.
10. Problem-solving question.
"""

import pytest
from model_1.general_intelligence.core import Model1GeneralIntelligence


@pytest.fixture
def engine():
    return Model1GeneralIntelligence()


def test_1_simple_addition(engine):
    """1. Simple addition test."""
    res = engine.process("Calculate 125 + 375", conversation_id="test_reas_1")
    assert res.status == "SUCCESS"
    assert "500" in res.content
    assert res.validation.mathematical_accuracy is True


def test_2_simple_subtraction(engine):
    """2. Simple subtraction test."""
    res = engine.process("Calculate 1000 - 450", conversation_id="test_reas_2")
    assert res.status == "SUCCESS"
    assert "550" in res.content
    assert res.validation.mathematical_accuracy is True


def test_3_multiplication(engine):
    """3. Multiplication test."""
    res = engine.process("Calculate 50 * 25", conversation_id="test_reas_3")
    assert res.status == "SUCCESS"
    assert "1250" in res.content
    assert res.validation.mathematical_accuracy is True


def test_4_division(engine):
    """4. Division test."""
    res = engine.process("Calculate 450 / 9", conversation_id="test_reas_4")
    assert res.status == "SUCCESS"
    assert "50" in res.content
    assert res.validation.mathematical_accuracy is True


def test_5_percentage_calculation(engine):
    """5. Percentage calculation test."""
    res = engine.process("What is 15% of 200?", conversation_id="test_reas_5")
    assert res.status == "SUCCESS"
    assert "30" in res.content
    assert res.validation.mathematical_accuracy is True


def test_6_basic_logical_problem(engine):
    """6. Basic logical problem test (categorical syllogism)."""
    res = engine.process("All humans are mortal. Socrates is a human. What follows?", conversation_id="test_reas_6")
    assert res.status == "SUCCESS"
    assert "mortal" in res.content.lower()
    assert res.validation.logical_consistency is True


def test_7_cause_and_effect_question(engine):
    """7. Cause-and-effect question test."""
    res = engine.process("If it rains, the ground gets wet. It is raining. What happens to the ground?", conversation_id="test_reas_7")
    assert res.status == "SUCCESS"
    assert "wet" in res.content.lower()
    assert res.validation.logical_consistency is True


def test_8_simple_comparison(engine):
    """8. Simple comparison test."""
    res = engine.process("Compare Python and C++.", conversation_id="test_reas_8")
    assert res.status == "SUCCESS"
    assert "python" in res.content.lower()
    assert "c++" in res.content.lower()


def test_9_multi_part_problem(engine):
    """9. Multi-part problem test."""
    prompt = "I have ₹10,000. I spent ₹2,500 on software and ₹1,500 on hosting. How much remains, and can you explain it?"
    res = engine.process(prompt, conversation_id="test_reas_9")
    assert res.status == "SUCCESS"
    assert "6,000" in res.content or "6000" in res.content
    assert "4,000" in res.content or "4000" in res.content
    assert res.validation.is_valid is True


def test_10_problem_solving_question(engine):
    """10. Problem-solving question test."""
    res = engine.process("How to solve a production latency bottleneck?", conversation_id="test_reas_10")
    assert res.status == "SUCCESS"
    assert len(res.content) > 30
    assert "root cause" in res.content.lower() or "verify" in res.content.lower()

