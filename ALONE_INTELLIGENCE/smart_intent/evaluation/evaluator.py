"""
ALONE SIRI Acceptance Test Evaluator.
Validates Smart Intent & Response Intelligence across all 10 benchmark test cases.
"""

import asyncio
import json
import os
import sys
from pathlib import Path

# Add backend directory to sys.path
backend_dir = Path(__file__).resolve().parents[3] / "BACKEND" / "alone_engine"
if str(backend_dir) not in sys.path:
    sys.path.insert(0, str(backend_dir))

from integrations.mistral.smart_intent import (
    OutputFormat,
    ResponseDepth,
    ResponseLengthController,
    SmartIntentIntelligence,
)
from integrations.mistral.trained_model_bridge import (
    AssistantMistralRequest,
    TrainedMistralBridge,
)


ACCEPTANCE_TESTS = [
    {
        "id": "T1",
        "input": "Google CEO name?",
        "expected_depth": ResponseDepth.EXACT,
        "expected_substring": "Sundar Pichai",
        "forbidden_terms": ["born", "Stanford", "biography", "career"],
    },
    {
        "id": "T2",
        "input": "Just the name of Google's founder",
        "expected_depth": ResponseDepth.EXACT,
        "expected_substring": "Larry Page and Sergey Brin",
        "forbidden_terms": ["Stanford", "garage", "biography"],
    },
    {
        "id": "T3",
        "input": "Google's current CEO, only name",
        "expected_depth": ResponseDepth.EXACT,
        "expected_exact": "Sundar Pichai",
        "forbidden_terms": ["Alphabet", "born", "biography", "is the"],
    },
    {
        "id": "T4",
        "input": "Who is Google's CEO?",
        "expected_depth": ResponseDepth.SHORT,
        "expected_substring": "Sundar Pichai",
        "max_words": 35,
    },
    {
        "id": "T5",
        "input": "Explain Google's CEO",
        "expected_depth": ResponseDepth.DETAILED,
        "expected_substring": "Sundar Pichai",
        "min_words": 20,
    },
    {
        "id": "T6",
        "input": "Google directors names only",
        "expected_depth": ResponseDepth.EXACT,
        "expected_substring": "Sundar Pichai, Ruth Porat",
        "forbidden_terms": ["biography", "born", "career"],
    },
    {
        "id": "T7",
        "input": "Open YouTube",
        "expected_depth": ResponseDepth.TASK_EXECUTION,
        "expected_action_type": "OPEN_APPLICATION",
        "expected_action_target": "YouTube",
    },
    {
        "id": "T8",
        "input": "What is YouTube?",
        "expected_depth": ResponseDepth.SHORT,
        "forbidden_action_type": "OPEN_APPLICATION",
        "expected_substring": "video",
    },
    {
        "id": "T9",
        "input": "Search latest Google AI news",
        "expected_depth": ResponseDepth.DEEP_RESEARCH,
        "requires_web_search": True,
    },
    {
        "id": "T10",
        "input": "Create a branch called fix-auth on arc-cloud-cli",
        "expected_depth": ResponseDepth.TASK_EXECUTION,
        "expected_action_type": "SYNC_GITHUB_REPOS",
    },
]


async def run_benchmark():
    print("=" * 65)
    print("ALONE Smart Intent & Response Intelligence (SIRI) Benchmark")
    print("=" * 65)

    passed = 0
    total = len(ACCEPTANCE_TESTS)

    for tc in ACCEPTANCE_TESTS:
        tid = tc["id"]
        q = tc["input"]
        print(f"\n[{tid}] Prompt: \"{q}\"")

        # 1. SIRI Direct Analysis
        siri = SmartIntentIntelligence.analyze(q)
        print(f"     SIRI Intent: {siri.intent.value} | Depth: {siri.response_depth.value}")

        # 2. End-to-end Trained Mistral Bridge
        g = await TrainedMistralBridge.build_grounding_payload(q)
        res = await TrainedMistralBridge.generate_response(AssistantMistralRequest(query=q))

        ans = res["content"].strip()
        action = res.get("action")
        print(f"     Answer: \"{ans}\"")
        if action:
            print(f"     Action: {action.get('type')} -> {action.get('target')}")

        # Verification checks
        errors = []

        if "expected_depth" in tc and siri.response_depth != tc["expected_depth"]:
            errors.append(f"Depth mismatch: expected {tc['expected_depth'].value}, got {siri.response_depth.value}")

        if "expected_exact" in tc and ans != tc["expected_exact"]:
            errors.append(f"Exact match failed: expected \"{tc['expected_exact']}\", got \"{ans}\"")

        if "expected_substring" in tc and tc["expected_substring"].lower() not in ans.lower():
            errors.append(f"Missing expected text: \"{tc['expected_substring']}\"")

        for f in tc.get("forbidden_terms", []):
            if f.lower() in ans.lower():
                errors.append(f"Forbidden term detected in minimal output: \"{f}\"")

        if "expected_action_type" in tc:
            if not action or action.get("type") != tc["expected_action_type"]:
                errors.append(f"Expected action {tc['expected_action_type']}, got {action}")

        if "forbidden_action_type" in tc:
            if action and action.get("type") == tc["forbidden_action_type"]:
                errors.append(f"Forbidden action triggered: {action.get('type')}")

        if "max_words" in tc and len(ans.split()) > tc["max_words"]:
            errors.append(f"Answer too long for short depth: {len(ans.split())} words > {tc['max_words']}")

        if "min_words" in tc and len(ans.split()) < tc["min_words"]:
            errors.append(f"Answer too short for detailed depth: {len(ans.split())} words < {tc['min_words']}")

        if errors:
            print(f"     ❌ FAILED: {'; '.join(errors)}")
        else:
            print(f"     ✅ PASSED")
            passed += 1

    print("\n" + "=" * 65)
    print(f"Results: {passed} / {total} tests passed ({round(passed / total * 100, 1)}%)")
    print("=" * 65)
    return passed == total


if __name__ == "__main__":
    success = asyncio.run(run_benchmark())
    sys.exit(0 if success else 1)
