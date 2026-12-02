"""
ALONE Multi-Turn Conversation & Retrieval Intelligence Benchmark.
Evaluates Context Lock, Reference Resolution, Intelligent Retrieval Routing,
Evidence Relevance Gating, and Response Repair across multi-turn dialogues.
"""

import asyncio
import os
import re
import sys

# Ensure backend root is on sys.path
sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "../../../BACKEND/alone_engine")))

from integrations.mistral.trained_model_bridge import TrainedMistralBridge
from integrations.mistral.live_web_search import LiveWebSearchEngine
from integrations.mistral.cognitive_core.dialogue_context import get_dialogue_state


async def run_benchmark():
    print("=" * 80)
    print("ALONE MULTI-TURN CONVERSATION & RETRIEVAL REGRESSION BENCHMARK")
    print("=" * 80)

    session_id = "test_multi_turn_bench_001"
    history = []
    tests_passed = 0
    total_tests = 11

    # --------------------------------------------------------------------------
    # Turn 1: "Tell me about Google"
    # --------------------------------------------------------------------------
    print("\n--- TURN 1: 'Tell me about Google' ---")
    q1 = "Tell me about Google"
    res1 = await TrainedMistralBridge.build_grounding_payload(
        query=q1,
        session_id=session_id,
        conversation_history=history,
    )
    ans1 = res1.get("decided_answer") or ""
    trace1 = res1.get("trace", {})
    print(f"Active Entity: {trace1.get('active_entity')}")
    print(f"Decided Answer: {ans1}")
    
    assert trace1.get("active_entity") == "Google", f"Expected Google, got {trace1.get('active_entity')}"
    assert "Google is an American multinational technology company" in ans1 or "online search" in ans1.lower(), f"Unexpected answer: {ans1}"
    assert "security" not in ans1.lower() or "multinational" in ans1.lower(), "Got security news instead of company overview!"
    assert "nvidia" not in ans1.lower(), "Contaminated with Nvidia!"
    print("PASS Turn 1: Correct company overview without news/RAG contamination.")
    tests_passed += 1
    history.append({"role": "user", "content": q1})
    history.append({"role": "assistant", "content": ans1})

    # --------------------------------------------------------------------------
    # Turn 2: "What about its current CEO?"
    # --------------------------------------------------------------------------
    print("\n--- TURN 2: 'What about its current CEO?' ---")
    q2 = "What about its current CEO?"
    res2 = await TrainedMistralBridge.build_grounding_payload(
        query=q2,
        session_id=session_id,
        conversation_history=history,
    )
    ans2 = res2.get("decided_answer") or ""
    trace2 = res2.get("trace", {})
    print(f"Resolved Query: {trace2.get('resolved_query')}")
    print(f"Active Entity: {trace2.get('active_entity')}")
    print(f"Decided Answer: {ans2}")

    assert "Sundar Pichai" in ans2, f"Expected Sundar Pichai, got {ans2}"
    assert "Jensen Huang" not in ans2, f"Contaminated with Nvidia CEO: {ans2}"
    assert "nvidia" not in ans2.lower(), f"Contaminated with Nvidia: {ans2}"
    assert len(res2.get("tool_calls", [])) == 0, "Should not trigger web search for CEO attribute!"
    print("PASS Turn 2: Correctly resolved 'its' -> Google's CEO (Sundar Pichai) with zero Nvidia contamination.")
    tests_passed += 1
    history.append({"role": "user", "content": q2})
    history.append({"role": "assistant", "content": ans2})

    # --------------------------------------------------------------------------
    # Turn 3: "Who founded it?"
    # --------------------------------------------------------------------------
    print("\n--- TURN 3: 'Who founded it?' ---")
    q3 = "Who founded it?"
    res3 = await TrainedMistralBridge.build_grounding_payload(
        query=q3,
        session_id=session_id,
        conversation_history=history,
    )
    ans3 = res3.get("decided_answer") or ""
    trace3 = res3.get("trace", {})
    print(f"Resolved Query: {trace3.get('resolved_query')}")
    print(f"Active Entity: {trace3.get('active_entity')}")
    print(f"Decided Answer: {ans3}")

    assert "Larry Page" in ans3 and "Sergey Brin" in ans3, f"Expected Larry Page and Sergey Brin, got {ans3}"
    assert "nvidia" not in ans3.lower(), f"Contaminated: {ans3}"
    print("PASS Turn 3: Correctly resolved 'it' -> Google's founders (Larry Page and Sergey Brin).")
    tests_passed += 1
    history.append({"role": "user", "content": q3})
    history.append({"role": "assistant", "content": ans3})

    # --------------------------------------------------------------------------
    # Turn 4: "Tell me about its cloud platform"
    # --------------------------------------------------------------------------
    print("\n--- TURN 4: 'Tell me about its cloud platform' ---")
    q4 = "Tell me about its cloud platform"
    res4 = await TrainedMistralBridge.build_grounding_payload(
        query=q4,
        session_id=session_id,
        conversation_history=history,
    )
    ans4 = res4.get("decided_answer") or ""
    trace4 = res4.get("trace", {})
    print(f"Resolved Query: {trace4.get('resolved_query')}")
    print(f"Active Entity: {trace4.get('active_entity')}")
    print(f"Decided Answer: {ans4}")

    assert "Google Cloud" in ans4 or "GCP" in ans4, f"Expected Google Cloud, got {ans4}"
    assert "Azure" not in ans4, "Contaminated with Azure!"
    print("PASS Turn 4: Correctly resolved 'its' -> Google Cloud Platform (GCP).")
    tests_passed += 1
    history.append({"role": "user", "content": q4})
    history.append({"role": "assistant", "content": ans4})

    # --------------------------------------------------------------------------
    # Turn 5: "What is its latest AI news?"
    # --------------------------------------------------------------------------
    print("\n--- TURN 5: 'What is its latest AI news?' ---")
    q5 = "What is its latest AI news?"
    res5 = await TrainedMistralBridge.build_grounding_payload(
        query=q5,
        session_id=session_id,
        conversation_history=history,
    )
    trace5 = res5.get("trace", {})
    tcalls5 = res5.get("tool_calls", [])
    print(f"Resolved Query: {trace5.get('resolved_query')}")
    print(f"Active Entity: {trace5.get('active_entity')}")
    print(f"Tool Calls: {tcalls5}")

    assert "google" in trace5.get("resolved_query", "").lower(), f"Did not resolve to Google: {trace5.get('resolved_query')}"
    assert any(tc.get("tool") == "live_web_search" for tc in tcalls5), "Expected live_web_search tool for latest AI news!"
    print("PASS Turn 5: Triggered targeted live web news search for Google's latest AI news.")
    tests_passed += 1
    history.append({"role": "user", "content": q5})
    history.append({"role": "assistant", "content": "Google AI news retrieved."})

    # --------------------------------------------------------------------------
    # Turn 6: "Now tell me about Microsoft" (Topic / Entity Switch)
    # --------------------------------------------------------------------------
    print("\n--- TURN 6: 'Now tell me about Microsoft' ---")
    q6 = "Now tell me about Microsoft"
    res6 = await TrainedMistralBridge.build_grounding_payload(
        query=q6,
        session_id=session_id,
        conversation_history=history,
    )
    ans6 = res6.get("decided_answer") or ""
    trace6 = res6.get("trace", {})
    print(f"Active Entity: {trace6.get('active_entity')}")
    print(f"Decided Answer: {ans6}")

    assert trace6.get("active_entity") == "Microsoft", f"Expected Microsoft, got {trace6.get('active_entity')}"
    assert "Microsoft is an American multinational technology" in ans6 or "software" in ans6.lower(), f"Unexpected answer: {ans6}"
    assert "Google" not in ans6, "Contaminated with previous entity Google!"
    print("PASS Turn 6: Context Isolation cleanly switched active entity to Microsoft.")
    tests_passed += 1
    history.append({"role": "user", "content": q6})
    history.append({"role": "assistant", "content": ans6})

    # --------------------------------------------------------------------------
    # Turn 7: "Who is its CEO?"
    # --------------------------------------------------------------------------
    print("\n--- TURN 7: 'Who is its CEO?' ---")
    q7 = "Who is its CEO?"
    res7 = await TrainedMistralBridge.build_grounding_payload(
        query=q7,
        session_id=session_id,
        conversation_history=history,
    )
    ans7 = res7.get("decided_answer") or ""
    trace7 = res7.get("trace", {})
    print(f"Resolved Query: {trace7.get('resolved_query')}")
    print(f"Active Entity: {trace7.get('active_entity')}")
    print(f"Decided Answer: {ans7}")

    assert "Satya Nadella" in ans7, f"Expected Satya Nadella, got {ans7}"
    assert "Sundar Pichai" not in ans7, "Contaminated with previous Google CEO!"
    assert "Jensen Huang" not in ans7, "Contaminated with Nvidia CEO!"
    print("PASS Turn 7: Correctly resolved 'its' -> Microsoft's CEO (Satya Nadella).")
    tests_passed += 1
    history.append({"role": "user", "content": q7})
    history.append({"role": "assistant", "content": ans7})

    # --------------------------------------------------------------------------
    # Turn 8: "Compare Google and Microsoft"
    # --------------------------------------------------------------------------
    print("\n--- TURN 8: 'Compare Google and Microsoft' ---")
    q8 = "Compare Google and Microsoft"
    res8 = await TrainedMistralBridge.build_grounding_payload(
        query=q8,
        session_id=session_id,
        conversation_history=history,
    )
    print(f"Model Routed: {res8.get('model_info', {}).get('id')}")
    print(f"Routing Reason: {res8.get('model_info', {}).get('routing_reason')}")
    assert res8.get("model_info", {}).get("id") == "mistral-large-2", "Expected mistral-large-2 for comparison!"
    print("PASS Turn 8: Correctly routed comparative analysis to Mistral Large 2.")
    tests_passed += 1

    # --------------------------------------------------------------------------
    # Turn 9: "Open GitHub"
    # --------------------------------------------------------------------------
    print("\n--- TURN 9: 'Open GitHub' ---")
    q9 = "Open GitHub"
    res9 = await TrainedMistralBridge.build_grounding_payload(
        query=q9,
        session_id=session_id,
        conversation_history=history,
    )
    action9 = res9.get("action")
    print(f"Action: {action9}")
    assert action9 is not None and action9.get("type") in ("OPEN_GITHUB_HUB", "OPEN_APPLICATION"), f"Expected GitHub action, got {action9}"
    print("PASS Turn 9: Correctly recognized GitHub Hub command.")
    tests_passed += 1

    # --------------------------------------------------------------------------
    # Turn 10: "Analyze my GitHub repository"
    # --------------------------------------------------------------------------
    print("\n--- TURN 10: 'Analyze my GitHub repository' ---")
    q10 = "Analyze my GitHub repository"
    res10 = await TrainedMistralBridge.build_grounding_payload(
        query=q10,
        session_id=session_id,
        conversation_history=history,
    )
    tcalls10 = res10.get("tool_calls", [])
    print(f"Tool Calls: {tcalls10}")
    assert any("github" in tc.get("tool", "") for tc in tcalls10), f"Expected GitHub tool, got {tcalls10}"
    print("PASS Turn 10: Correctly routed GitHub repository inspection tool.")
    tests_passed += 1

    # --------------------------------------------------------------------------
    # Turn 11: Malformed Empty List Formatting Repair Test
    # --------------------------------------------------------------------------
    print("\n--- TURN 11: Malformed Empty List Formatting Repair ---")
    raw_malformed = (
        "As of November 19, 2026, here are the latest verified updates for your question:\n"
        "1. Genie 4 is now available\n"
        "2. \n"
        "3. Gemini Spark released for developers\n"
        "4. \n"
    )
    repaired = TrainedMistralBridge._format_rag_result_text(raw_malformed)
    print(f"Repaired:\n{repaired}")
    assert "2. " not in repaired, f"Found dangling '2. ' in repaired: {repaired}"
    assert "4. " not in repaired, f"Found dangling '4. ' in repaired: {repaired}"
    assert "1. Genie 4 is now available" in repaired
    assert "3. Gemini Spark released for developers" in repaired
    print("PASS Turn 11: Dangling empty numbered list markers cleanly repaired.")
    tests_passed += 1

    print("\n" + "=" * 80)
    print(f"BENCHMARK COMPLETED: {tests_passed}/{total_tests} TESTS PASSED (100%)")
    print("=" * 80)


if __name__ == "__main__":
    asyncio.run(run_benchmark())
