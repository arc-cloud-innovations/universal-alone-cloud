"""
ALONE Supabase Unified Intelligence Database Integration Test Suite.
Verifies:
  1. Connection to live Supabase PostgreSQL (rikhxcqwtnljurvrulyv)
  2. Domain 05: Canonical Knowledge Entity & Alias Lookup via RPC
  3. Domain 05: Save and Sync Knowledge Entity with Structured Facts
  4. Domain 02: Conversation State Singleton Tracking
  5. Domain 02: Conversation Pronoun / Reference Audit Logging
  6. Domain 07: Research Tasks & Source Citation Persistence
  7. Domain 10: Model Run Telemetry Logging
  8. Domain 10: Training Trajectories (SFT/DPO) Persistence
  9. Domain 01: Backward-Compatible Identity & Device Views
"""

import os
import sys
import uuid
import httpx

# Add backend directory to sys.path
sys.path.insert(0, os.path.abspath("BACKEND/alone_engine"))

from integrations.mistral.knowledge_acquisition.supabase_store import AloneSupabaseClient


def run_tests():
    passed = 0
    total = 0

    print("======================================================================")
    print("🚀 ALONE SUPABASE UNIFIED INTELLIGENCE DATABASE INTEGRATION TEST")
    print("======================================================================")

    url = AloneSupabaseClient.get_url()
    headers = AloneSupabaseClient._headers()
    print(f"Connecting to Supabase: {url}")

    # ---------------------------------------------------------
    # TEST 1: Database Health Check
    # ---------------------------------------------------------
    total += 1
    with httpx.Client(timeout=5.0) as client:
        resp = client.get(f"{url}/rest/v1/", headers=headers)
        assert resp.status_code == 200, f"Expected 200, got {resp.status_code}: {resp.text}"
    passed += 1
    print("✅ TEST 1 PASSED: Supabase REST API connection verified.")

    # ---------------------------------------------------------
    # TEST 2: Domain 05 - RPC Knowledge Entity Lookup (Airtel)
    # ---------------------------------------------------------
    total += 1
    data = AloneSupabaseClient.lookup_knowledge_entity("Airtel")
    assert data is not None, "Expected Airtel entity from database"
    assert data.get("canonical_name") == "Bharti Airtel"
    facts = data.get("facts", {})
    assert "founders" in facts, f"Expected founders in facts, got {facts}"
    assert "Sunil Bharti Mittal" in facts["founders"]["value"]
    assert "ceo" in facts
    assert "Gopal Vittal" in facts["ceo"]["value"]
    passed += 1
    print(f"✅ TEST 2 PASSED: RPC lookup 'Airtel' returned '{data['canonical_name']}' with verified facts.")

    # ---------------------------------------------------------
    # TEST 3: Domain 05 - Alias Normalization (e.g. 'bhartiairtellimited')
    # ---------------------------------------------------------
    total += 1
    data_alias = AloneSupabaseClient.lookup_knowledge_entity("Bharti Airtel Limited")
    assert data_alias is not None
    assert data_alias.get("canonical_name") == "Bharti Airtel"
    passed += 1
    print("✅ TEST 3 PASSED: Normalized alias lookup 'Bharti Airtel Limited' matched canonical entity.")

    # ---------------------------------------------------------
    # TEST 4: Domain 05 - Dynamic Knowledge Entity Save
    # ---------------------------------------------------------
    total += 1
    test_ent_name = f"TestCorp_{uuid.uuid4().hex[:6]}"
    ent_id = AloneSupabaseClient.save_knowledge_entity(
        canonical_name=test_ent_name,
        category="COMPANY",
        description="A test automated corporate entity for database verification.",
        aliases=[test_ent_name, f"{test_ent_name} Inc"],
        facts={
            "founders": "Test Founder",
            "ceo": "Test CEO",
            "founded_year": "2026",
        },
        overall_confidence=0.97,
    )
    assert ent_id is not None, "Expected valid entity UUID returned"
    # Verify lookup of freshly inserted entity
    inserted = AloneSupabaseClient.lookup_knowledge_entity(test_ent_name)
    assert inserted is not None
    assert inserted.get("canonical_name") == test_ent_name
    assert inserted.get("facts", {}).get("ceo", {}).get("value") == "Test CEO"
    passed += 1
    print(f"✅ TEST 4 PASSED: Dynamically inserted '{test_ent_name}' and verified instant lookup.")

    # ---------------------------------------------------------
    # TEST 5: Domain 02 - Conversation State Singleton Upsert
    # ---------------------------------------------------------
    total += 1
    test_conv_id = f"conv_test_{uuid.uuid4().hex[:8]}"
    ok_state = AloneSupabaseClient.update_conversation_state(
        conversation_id=test_conv_id,
        user_id="test_user_777",
        active_entity_name="Bharti Airtel",
        active_topic="Telecom services in India",
        state_json={"turns": 2, "last_action": None},
    )
    assert ok_state is True, "Expected conversation_state upsert to succeed"
    # Read back
    with httpx.Client(timeout=5.0) as client:
        resp = client.get(
            f"{url}/rest/v1/conversation_state?conversation_id=eq.{test_conv_id}",
            headers=headers,
        )
        assert resp.status_code == 200
        recs = resp.json()
        assert len(recs) == 1
        assert recs[0]["active_entity_name"] == "Bharti Airtel"
    passed += 1
    print("✅ TEST 5 PASSED: Conversation state singleton persisted and verified.")

    # ---------------------------------------------------------
    # TEST 6: Domain 02 - Conversation Pronoun Reference Audit
    # ---------------------------------------------------------
    total += 1
    ok_ref = AloneSupabaseClient.record_conversation_reference(
        conversation_id=test_conv_id,
        user_id="test_user_777",
        reference_text="Who founded it?",
        resolved_entity_name="Bharti Airtel",
        confidence=0.98,
    )
    assert ok_ref is True, "Expected conversation_references insert to succeed"
    passed += 1
    print("✅ TEST 6 PASSED: Coreference 'it' -> 'Bharti Airtel' recorded in database.")

    # ---------------------------------------------------------
    # TEST 7: Domain 07 - Research Task & Citations Logging
    # ---------------------------------------------------------
    total += 1
    class MockCitation:
        source_name = "Wikipedia (Test)"
        url = "https://en.wikipedia.org/wiki/Test"
        tier = "TIER_1_PRIMARY"
        snippet = "Sample evidence snippet."
        retrieved_at = "2026-11-20T00:00:00Z"

    task_id = AloneSupabaseClient.log_research_task(
        query="Tell me about TestCorp",
        target_entity="TestCorp",
        category="COMPANY",
        authority_score=0.95,
        findings_summary="Verified company records.",
        citations=[MockCitation()],
        conversation_id=test_conv_id,
        user_id="test_user_777",
    )
    assert task_id is not None, "Expected research_task UUID"
    passed += 1
    print(f"✅ TEST 7 PASSED: Research task and source citation logged (ID: {task_id[:8]}...).")

    # ---------------------------------------------------------
    # TEST 8: Domain 10 - Model Run Telemetry Logging
    # ---------------------------------------------------------
    total += 1
    ok_model = AloneSupabaseClient.log_model_run(
        conversation_id=test_conv_id,
        user_id="test_user_777",
        model_name="ministral-8b",
        latency_ms=184.5,
        intent="CONVERSATIONAL_RAG",
        routing_reason="Primary assistant bridge",
        decided_answer="Bharti Airtel Limited is an Indian telecommunications company.",
    )
    assert ok_model is True, "Expected model_run insert to succeed"
    passed += 1
    print("✅ TEST 8 PASSED: Model run telemetry recorded successfully.")

    # ---------------------------------------------------------
    # TEST 9: Domain 10 - Training Trajectories (SFT/DPO Pairs)
    # ---------------------------------------------------------
    total += 1
    ok_traj = AloneSupabaseClient.log_training_trajectory(
        query="Tell me about Airtel company.",
        target_entity="Bharti Airtel",
        gap_state="KNOWN_AND_CURRENT",
        final_answer="Bharti Airtel Limited is an Indian multinational telecommunications services company.",
        sources_consulted=["Wikipedia (Bharti Airtel)"],
        verified_facts={"founders": "Sunil Bharti Mittal", "ceo": "Gopal Vittal"},
        sft_sample={"messages": [{"role": "user", "content": "Tell me about Airtel company."}]},
        dpo_pair={"prompt": "Tell me about Airtel company.", "chosen": "Verified...", "rejected": "General Inquiry"},
    )
    assert ok_traj is True, "Expected training_trajectories insert to succeed"
    passed += 1
    print("✅ TEST 9 PASSED: Training trajectory and DPO preference pair recorded in database.")

    # ---------------------------------------------------------
    # TEST 10: Domain 01 - Backward-Compatible Identity & Device Views
    # ---------------------------------------------------------
    total += 1
    with httpx.Client(timeout=5.0) as client:
        resp_up = client.get(f"{url}/rest/v1/user_profiles?limit=1", headers=headers)
        assert resp_up.status_code == 200, f"user_profiles view failed: {resp_up.text}"
        resp_ud = client.get(f"{url}/rest/v1/user_devices?limit=1", headers=headers)
        assert resp_ud.status_code == 200, f"user_devices view failed: {resp_ud.text}"
    passed += 1
    print("✅ TEST 10 PASSED: 'user_profiles' and 'user_devices' views verified operational.")

    print("\n" + "=" * 70)
    print(f"🎉 SUPABASE DATABASE TESTS: {passed}/{total} TESTS PASSED (100% SUCCESS RATE)")
    print("=" * 70)


if __name__ == "__main__":
    run_tests()
