"""CONVERSATION TESTS for ALONE Model 1 — General Intelligence (Basic Level).
Implements the 10 mandated conversation test cases:
1. Ordinary greeting.
2. General question.
3. Concept explanation.
4. Multi-turn conversation.
5. Follow-up question.
6. Reference to an earlier message.
7. Incomplete user question.
8. Conversation restoration.
9. Multiple conversation isolation.
10. Contradictory conversation context.
"""

import pytest
from model_1.general_intelligence.core import Model1GeneralIntelligence


@pytest.fixture
def engine():
    return Model1GeneralIntelligence()


def test_1_ordinary_greeting(engine):
    """1. Ordinary greeting test."""
    res = engine.process("Hello! Good morning.", conversation_id="test_convo_1")
    assert res.status == "SUCCESS"
    assert any(w in res.content.lower() for w in ["hello", "alone", "assist"])
    assert res.capability.value == "CONVERSATION"


def test_2_general_question(engine):
    """2. General question test."""
    res = engine.process("What is the meaning of life?", conversation_id="test_convo_2")
    assert res.status == "SUCCESS"
    assert len(res.content) > 10
    assert res.capability.value == "CONVERSATION"


def test_3_concept_explanation(engine):
    """3. Concept explanation test."""
    res = engine.process("Explain photosynthesis.", conversation_id="test_convo_3")
    assert res.status == "SUCCESS"
    assert "photosynthesis" in res.content.lower()
    assert "light" in res.content.lower() or "glucose" in res.content.lower()


def test_4_multi_turn_conversation(engine):
    """4. Multi-turn conversation test."""
    conv_id = "test_convo_4"
    res1 = engine.process("Hi, I want to talk about astronomy.", conversation_id=conv_id)
    assert res1.status == "SUCCESS"
    res2 = engine.process("What is gravity?", conversation_id=conv_id)
    assert res2.status == "SUCCESS"
    assert "gravity" in res2.content.lower()
    history = engine.history_store.get_history(conv_id)
    assert len(history) == 2


def test_5_follow_up_question(engine):
    """5. Follow-up question test."""
    conv_id = "test_convo_5"
    engine.process("Explain photosynthesis.", conversation_id=conv_id)
    res_follow = engine.process("Tell me more.", conversation_id=conv_id)
    assert res_follow.status == "SUCCESS"
    assert len(res_follow.content) > 20


def test_6_reference_to_earlier_message(engine):
    """6. Reference to an earlier message (pronoun resolution)."""
    conv_id = "test_convo_6"
    engine.process("Who was Albert Einstein?", conversation_id=conv_id)
    res_pronoun = engine.process("What did he win the Nobel Prize for?", conversation_id=conv_id)
    assert res_pronoun.status == "SUCCESS"
    assert len(res_pronoun.content) > 10


def test_7_incomplete_user_question(engine):
    """7. Incomplete user question detection."""
    conv_id = "test_convo_7"
    res = engine.process("And then what if", conversation_id=conv_id)
    assert res.status == "SUCCESS"
    assert "incomplete" in res.content.lower() or "provide more details" in res.content.lower()


def test_8_conversation_restoration(engine):
    """8. Conversation restoration test."""
    conv_id = "test_convo_8"
    user_id = "user_alpha"
    engine.process("I am building a web app.", conversation_id=conv_id, user_id=user_id)
    engine.process("It uses Python.", conversation_id=conv_id, user_id=user_id)
    
    # Restore session
    session = engine.history_store.restore_session(conv_id, user_id=user_id)
    assert session is not None
    assert len(session.turns) == 2
    assert session.turns[0].user_message == "I am building a web app."
    assert session.turns[1].user_message == "It uses Python."


def test_9_multiple_conversation_isolation(engine):
    """9. Multiple conversation isolation test."""
    user1 = "user_1"
    user2 = "user_2"
    conv_shared_name = "conv_shared"

    engine.process("My secret key is ALPHA123", conversation_id=conv_shared_name, user_id=user1)
    engine.process("Hello world", conversation_id=conv_shared_name, user_id=user2)

    hist1 = engine.history_store.get_history(conv_shared_name, user_id=user1)
    hist2 = engine.history_store.get_history(conv_shared_name, user_id=user2)

    assert len(hist1) == 1
    assert "ALPHA123" in hist1[0].user_message
    assert len(hist2) == 1
    assert "ALPHA123" not in hist2[0].user_message, "User 2 must not see User 1 data"


def test_10_contradictory_conversation_context(engine):
    """10. Contradictory conversation context test."""
    conv_id = "test_convo_10"
    res = engine.process("Is it possible for something to be entirely black and entirely white at the same time?", conversation_id=conv_id)
    assert res.status == "SUCCESS"
    assert "impossible" in res.content.lower() or "contradiction" in res.content.lower() or "cannot" in res.content.lower()

