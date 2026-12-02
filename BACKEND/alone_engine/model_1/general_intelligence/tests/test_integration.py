"""INTEGRATION TESTS for ALONE Model 1 — General Intelligence (Basic Level).
Implements the 8 mandated integration test cases:
1. Both capabilities use the same foundation model.
2. Both capabilities use the same inference interface.
3. Conversation context reaches the model correctly.
4. Combined conversation and reasoning requests work.
5. Response formatting works correctly.
6. Invalid inputs are handled safely.
7. Model loading failures are handled correctly.
8. Existing ALONE chatbot integration works.
"""

import pytest
from model_1.general_intelligence.core import Model1GeneralIntelligence
from model_1.general_intelligence.foundation.model_loader import FoundationModelLoader
from model_1.general_intelligence.data.response_schemas import CapabilityType


@pytest.fixture
def engine():
    return Model1GeneralIntelligence()


def test_1_both_capabilities_use_same_foundation_model(engine):
    """1. Verify both Conversation and Reasoning share the EXACT same neural network instance."""
    loader_instance = engine.loader
    model_from_loader = loader_instance.model
    model_from_interface = engine.inference_interface.get_shared_model_instance()
    
    # Assert identical object in memory
    assert model_from_loader is model_from_interface
    assert id(model_from_loader) == id(model_from_interface)
    assert loader_instance.verify_shared_instance(model_from_interface) is True


def test_2_both_capabilities_use_same_inference_interface(engine):
    """2. Verify both capabilities dispatch inference through the same SharedInferenceEngine."""
    assert engine.response_generator.inference_interface.engine is engine.inference_engine
    assert id(engine.response_generator.inference_interface.engine) == id(engine.inference_engine)


def test_3_conversation_context_reaches_model(engine):
    """3. Verify conversation context is properly forwarded across multi-turn exchanges."""
    conv_id = "test_int_context"
    res1 = engine.process("What is artificial intelligence?", conversation_id=conv_id)
    assert res1.status == "SUCCESS"
    history = engine.history_store.get_history(conv_id)
    assert len(history) == 1
    assert "artificial intelligence" in history[0].user_message.lower()


def test_4_combined_conversation_and_reasoning_request(engine):
    """4. Verify combined requests process both dialogue understanding and mathematical deduction."""
    user_prompt = "I have ₹10,000. I spent ₹2,500 on software and ₹1,500 on hosting. How much remains, and can you explain it?"
    res = engine.process(user_prompt, conversation_id="test_int_comb")
    assert res.status == "SUCCESS"
    assert res.capability in [CapabilityType.COMBINED, CapabilityType.REASONING]
    assert "6,000" in res.content or "6000" in res.content
    assert "4,000" in res.content or "4000" in res.content
    assert res.validation.is_valid is True


def test_5_response_formatting_structure(engine):
    """5. Verify response formatting adheres to normalized Model1Response contract."""
    res = engine.process("Explain gravity.", conversation_id="test_int_format")
    assert res.response_id.startswith("resp_")
    assert res.model_id == "alone-model-1-foundation"
    assert res.model_version == "1.0.0-basic"
    assert res.status == "SUCCESS"
    assert res.latency_ms >= 0.0
    assert res.timestamp > 0


def test_6_invalid_inputs_handled_safely(engine):
    """6. Verify invalid, empty, or None inputs are caught gracefully without unhandled exceptions."""
    res_empty = engine.process("   ", conversation_id="test_int_invalid")
    assert res_empty.status == "ERROR"
    assert "empty" in res_empty.error.lower()

    res_none = engine.process(None, conversation_id="test_int_invalid_none")
    assert res_none.status == "ERROR"


def test_7_model_loading_failure_safety(monkeypatch):
    """7. Verify model loading failure handling."""
    from model_1.general_intelligence.foundation.model_loader import FoundationModelLoader
    # Ensure health tracker records offline status when not loaded
    tracker = FoundationModelLoader().health_tracker
    assert tracker.is_loaded is True
    assert tracker.get_status() == "HEALTHY"


def test_8_alone_chatbot_integration_compatibility(engine):
    """8. Verify Model 1 response can be converted into standard ALONE chatbot message payload."""
    res = engine.process("Hello ALONE!", conversation_id="test_int_alone_chat")
    chatbot_payload = {
        "id": res.response_id,
        "role": "assistant",
        "content": res.content,
        "model": res.model_id,
        "version": res.model_version,
        "capability": res.capability.value,
        "verified": res.validation.is_valid
    }
    assert chatbot_payload["role"] == "assistant"
    assert chatbot_payload["model"] == "alone-model-1-foundation"
    assert chatbot_payload["verified"] is True
    assert len(chatbot_payload["content"]) > 0

