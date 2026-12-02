#!/usr/bin/env python3
"""
Brain Prompt & Schema Verification Test.
Tests prompt templates against mock intents and schema compliance.
"""

import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

def test_schemas_and_mocks():
    schema_path = ROOT / "schemas" / "intent_schema.json"
    mocks_path = ROOT / "test" / "mock_intents.json"
    prompt_path = ROOT / "prompts" / "system_prompt.txt"

    assert schema_path.exists(), f"Missing schema at {schema_path}"
    assert mocks_path.exists(), f"Missing mocks at {mocks_path}"
    assert prompt_path.exists(), f"Missing prompt at {prompt_path}"

    with open(schema_path) as f:
        schema = json.load(f)
    with open(mocks_path) as f:
        mocks = json.load(f)

    allowed_intents = schema["properties"]["intent"]["enum"]

    for case in mocks:
        intent = case["expected_intent"]
        assert intent in allowed_intents, f"Intent {intent} not in allowed schema enum!"

    print(f"✓ Verified {len(mocks)} mock test cases against intent schema.")

if __name__ == "__main__":
    test_schemas_and_mocks()
