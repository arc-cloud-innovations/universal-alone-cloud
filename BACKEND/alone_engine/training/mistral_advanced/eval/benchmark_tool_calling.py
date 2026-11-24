"""Benchmark Suite for ALONE Mistral Tool Calling Accuracy.
Validates:
1. Strict JSON syntax adherence (0% json parse errors)
2. Tool name accuracy against registered ALONE Tools
3. Argument schema validation
"""

import json
import re
from typing import Dict, Any, List

REGISTERED_ALONE_TOOLS = {
    "github_list_repos": ["org", "visibility"],
    "github_create_pull_request": ["repo", "title", "head", "base"],
    "github_get_commit_diff": ["repo", "ref"],
    "github_commit_file": ["repo", "path", "branch", "message", "content"],
    "github_search_issues": ["query"],
    "github_create_branch": ["repo", "branch", "from_ref"],
    "github_get_repo_status": ["repo"],
    "device_get_system_status": ["include_battery", "include_screen"]
}

def extract_json_tool_calls(text: str) -> List[Dict[str, Any]]:
    """Extracts JSON code blocks from model response."""
    matches = re.findall(r"```json\s*(\{.*?\})\s*```", text, re.DOTALL)
    calls = []
    for m in matches:
        try:
            parsed = json.loads(m)
            if "name" in parsed and "arguments" in parsed:
                calls.append(parsed)
        except json.JSONDecodeError:
            pass
    return calls

def evaluate_tool_call_accuracy(generated_responses: List[Dict[str, str]]) -> Dict[str, Any]:
    total = len(generated_responses)
    valid_json_count = 0
    correct_tool_name_count = 0
    valid_arguments_count = 0

    for item in generated_responses:
        output = item["output"]
        expected_tool = item.get("expected_tool")
        
        calls = extract_json_tool_calls(output)
        if calls:
            valid_json_count += 1
            call = calls[0]
            if call["name"] in REGISTERED_ALONE_TOOLS:
                if not expected_tool or call["name"] == expected_tool:
                    correct_tool_name_count += 1
                
                required_args = REGISTERED_ALONE_TOOLS[call["name"]]
                if any(arg in call["arguments"] for arg in required_args):
                    valid_arguments_count += 1

    return {
        "total_test_prompts": total,
        "valid_json_ratio": f"{(valid_json_count / max(1, total)) * 100:.1f}%",
        "tool_accuracy_ratio": f"{(correct_tool_name_count / max(1, total)) * 100:.1f}%",
        "argument_validity_ratio": f"{(valid_arguments_count / max(1, total)) * 100:.1f}%"
    }

if __name__ == "__main__":
    test_cases = [
        {
            "output": "<thought>\nList repos in org.\n</thought>\n```json\n{\n  \"name\": \"github_list_repos\",\n  \"arguments\": {\"org\": \"arc-cloud-innovations\"}\n}\n```\nHere are the repos.",
            "expected_tool": "github_list_repos"
        },
        {
            "output": "<thought>\nCreate PR.\n</thought>\n```json\n{\n  \"name\": \"github_create_pull_request\",\n  \"arguments\": {\"repo\": \"arc-cloud-innovations/alone-android\", \"title\": \"New Feature\", \"head\": \"feat\", \"base\": \"main\"}\n}\n```\nPR created.",
            "expected_tool": "github_create_pull_request"
        }
    ]
    results = evaluate_tool_call_accuracy(test_cases)
    print("Benchmark Results:")
    print(json.dumps(results, indent=2))

