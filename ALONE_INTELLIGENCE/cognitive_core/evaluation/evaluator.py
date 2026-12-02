"""
ALONE Universal Cognitive Intelligence Benchmark Evaluator.
Executes the canonical 15 acceptance tests from Section 11 of the specification.
"""

import json
import os
import sys
from pathlib import Path

# Add project root and intelligence root to sys.path
root_dir = Path(__file__).resolve().parents[3]
intel_dir = root_dir / "ALONE_INTELLIGENCE"
if str(root_dir) not in sys.path:
    sys.path.insert(0, str(root_dir))
if str(intel_dir) not in sys.path:
    sys.path.insert(0, str(intel_dir))

from cognitive_core import AloneCognitiveCore, get_dialogue_state


def run_benchmark():
    benchmark_name = sys.argv[1] if len(sys.argv) > 1 else ("benchmark_24.jsonl" if (Path(__file__).parent / "benchmark_24.jsonl").exists() else "benchmark.jsonl")
    benchmark_path = Path(__file__).parent / benchmark_name
    with open(benchmark_path, "r", encoding="utf-8") as f:
        cases = [json.loads(line.strip()) for line in f if line.strip()]

    print("=" * 70)
    print("ALONE Universal Cognitive Intelligence (JARVIS-Core) Benchmark")
    print("=" * 70)

    passed_count = 0
    total_count = len(cases)
    session_id = "eval_session_benchmark"
    dialogue = get_dialogue_state(session_id=session_id)

    for c in cases:
        test_id = c["test_id"]
        prompt = c["input"]
        exp_intent = c.get("expected_intent")
        exp_depth = c.get("expected_depth")
        exp_exact = c.get("expected_exact")
        exp_sub = c.get("expected_substring")
        exp_act = c.get("expected_action")
        exp_target = c.get("expected_target")
        exp_no_action = c.get("expected_no_action", False)
        req_confirm = c.get("requires_confirmation", False)
        forb_sub = c.get("forbidden_substring")
        case_session = c.get("session_id", session_id)

        result = AloneCognitiveCore.process(query=prompt, session_id=case_session)
        errors = []

        # Intent validation
        if exp_intent and result.intent_graph.primary_intent.value != exp_intent:
            errors.append(f"Intent mismatch: got {result.intent_graph.primary_intent.value}, expected {exp_intent}")

        # Depth validation
        if exp_depth and result.intent_graph.response_depth.value != exp_depth:
            errors.append(f"Depth mismatch: got {result.intent_graph.response_depth.value}, expected {exp_depth}")

        # Exact match validation
        if exp_exact and result.final_answer.strip() != exp_exact.strip():
            errors.append(f"Exact match mismatch: got '{result.final_answer.strip()}', expected '{exp_exact.strip()}'")

        # Substring validation
        if exp_sub and exp_sub.lower() not in result.final_answer.lower():
            errors.append(f"Missing expected substring: '{exp_sub}'")

        # Forbidden substring validation
        if forb_sub and forb_sub.lower() in result.final_answer.lower():
            errors.append(f"Forbidden substring detected: '{forb_sub}'")

        # Action validation
        if exp_act:
            if not result.action or result.action.get("type") != exp_act:
                errors.append(f"Action mismatch: got {result.action.get('type') if result.action else None}, expected {exp_act}")
        if exp_target:
            if not result.action or result.action.get("target") != exp_target:
                errors.append(f"Action target mismatch: got {result.action.get('target') if result.action else None}, expected {exp_target}")
        if exp_no_action and result.action is not None:
            errors.append(f"Unexpected action executed for conceptual query: {result.action}")

        # Confirmation validation
        if req_confirm and not result.requires_confirmation:
            errors.append("Confirmation requirement not enforced for destructive task")

        if not errors:
            passed_count += 1
            print(f"[{test_id}] Prompt: \"{prompt}\"")
            print(f"     Intent: {result.intent_graph.primary_intent.value} | Mode: {result.reasoning.mode.value} | Depth: {result.intent_graph.response_depth.value}")
            answer_preview = result.final_answer.replace("\n", " ")[:90]
            print(f"     Answer: \"{answer_preview}...\"")
            if result.action:
                print(f"     Action: {result.action['type']} -> {result.action.get('target')}")
            if result.requires_confirmation:
                print(f"     Safety Gate: CONFIRMATION_REQUIRED")
            print("     ✅ PASSED\n")
        else:
            print(f"[{test_id}] Prompt: \"{prompt}\"")
            print(f"     ❌ FAILED: {'; '.join(errors)}\n")

    print("=" * 70)
    print(f"Results: {passed_count} / {total_count} tests passed ({(passed_count / total_count) * 100:.1f}%)")
    print("=" * 70)

    if passed_count != total_count:
        sys.exit(1)


if __name__ == "__main__":
    run_benchmark()
