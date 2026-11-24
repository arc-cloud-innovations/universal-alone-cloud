"""ALONE Synthetic & Curated Dataset Generator for Mistral Advanced Training.
Generates high-fidelity multi-turn instruction datasets covering:
1. GitHub Control Mode (API tools, git diffs, PR reviews, CI/CD automation)
2. General Intelligence & ReAct Planning (<thought> step-by-step logic)
3. Direct Preference Optimization (Chosen vs Rejected alignment pairs)
"""

import json
import os
import random
from typing import List, Dict, Any

OUTPUT_DIR = os.path.dirname(os.path.abspath(__file__))

GITHUB_REPOS = [
    "arc-cloud-innovations/arc-cloud-cli",
    "arc-cloud-innovations/alone-android",
    "arc-cloud-innovations/alone-engine",
    "arc-cloud-innovations/stone-foundation-v1",
    "arc-cloud-innovations/universal-cloud-workspace"
]

def generate_github_control_dataset(num_samples: int = 150) -> List[Dict[str, Any]]:
    """Synthesize GitHub Control Mode instructions with deterministic JSON tool calling."""
    samples = []
    
    templates = [
        {
            "action": "list_repos",
            "user_prompts": [
                "List all my repositories in arc-cloud-innovations.",
                "Show my active GitHub repositories with open pull request counts.",
                "Fetch repository overview for arc-cloud-innovations."
            ],
            "thought": "The user wants an overview of repositories in their organization. I should invoke the 'github_list_repos' tool with the org filter.",
            "tool_call": {
                "name": "github_list_repos",
                "arguments": {"org": "arc-cloud-innovations", "visibility": "all", "sort": "updated"}
            },
            "response": "Here are your active repositories under arc-cloud-innovations:\n- `arc-cloud-cli` (Updated 2h ago)\n- `alone-android` (Updated 10m ago)\n- `alone-engine` (Updated yesterday)"
        },
        {
            "action": "create_pr",
            "user_prompts": [
                "Create a pull request from branch 'feature/github-mode' into 'main' for alone-android.",
                "Open PR: merge feature/github-mode into main in alone-android titled 'Add GitHub Mode Toggle'.",
                "Submit PR to alone-android with title 'Feature: GitHub Control Mode' and head 'feature/github-mode'."
            ],
            "thought": "User requests a PR creation. Required params: repository, head branch, base branch, title, and body. I will format a structured pull request description.",
            "tool_call": {
                "name": "github_create_pull_request",
                "arguments": {
                    "repo": "arc-cloud-innovations/alone-android",
                    "title": "feat(chat): Add GitHub Control Mode toggle & dynamic model switching",
                    "head": "feature/github-mode",
                    "base": "main",
                    "body": "## Summary\n- Introduces GitHub ON/OFF mode switch in chat TopAppBar\n- Connects AgentModeManager with Supabase user_agent_modes\n- Restricts GitHub tool suggestion pills to GitHub mode"
                }
            },
            "response": "Pull request successfully created:\n**PR #42**: feat(chat): Add GitHub Control Mode toggle & dynamic model switching\n**URL**: `https://github.com/arc-cloud-innovations/alone-android/pull/42`"
        },
        {
            "action": "inspect_diff",
            "user_prompts": [
                "Inspect the git diff of commit HEAD~1 in alone-engine.",
                "Show changes introduced in the latest commit of alone-engine.",
                "Review git diff for the latest commit in alone-engine."
            ],
            "thought": "User wants to inspect the diff for HEAD~1. I'll execute 'github_get_commit_diff' to analyze modifications, additions, and deletions.",
            "tool_call": {
                "name": "github_get_commit_diff",
                "arguments": {"repo": "arc-cloud-innovations/alone-engine", "ref": "HEAD~1"}
            },
            "response": "Diff inspection complete:\n- Modified: `training/mistral_advanced/engine/sft_trainer.py` (+84, -12)\n- Added: `configs/sft_config.yaml` (+52)\nKey changes implement response-only loss masking and gradient accumulation."
        },
        {
            "action": "add_ci_workflow",
            "user_prompts": [
                "Add a GitHub Actions CI workflow to arc-cloud-cli to run pytest on pull requests.",
                "Create a .github/workflows/ci.yml in arc-cloud-cli for Python testing.",
                "Set up automated CI testing pipeline for arc-cloud-cli."
            ],
            "thought": "User wants a CI workflow added. I will generate the workflow YAML and call 'github_commit_file' to write '.github/workflows/ci.yml'.",
            "tool_call": {
                "name": "github_commit_file",
                "arguments": {
                    "repo": "arc-cloud-innovations/arc-cloud-cli",
                    "path": ".github/workflows/ci.yml",
                    "branch": "main",
                    "message": "ci: Add pytest workflow for push and pull_request",
                    "content": "name: CI\non: [push, pull_request]\njobs:\n  test:\n    runs-on: ubuntu-latest\n    steps:\n      - uses: actions/checkout@v4\n      - uses: actions/setup-python@v5\n        with:\n          python-version: '3.12'\n      - run: pip install -e .[test] && pytest"
                }
            },
            "response": "Committed GitHub Actions workflow to `.github/workflows/ci.yml` on branch `main` in `arc-cloud-innovations/arc-cloud-cli`."
        },
        {
            "action": "triage_issues",
            "user_prompts": [
                "Show open bug issues across all arc-cloud-innovations repositories.",
                "List unresolved bugs in alone-android and alone-engine.",
                "Triage open issues labeled 'bug'."
            ],
            "thought": "User asks for bug issues. I should query the GitHub Search Issues API with 'label:bug state:open org:arc-cloud-innovations'.",
            "tool_call": {
                "name": "github_search_issues",
                "arguments": {
                    "query": "org:arc-cloud-innovations is:issue is:open label:bug",
                    "sort": "updated",
                    "order": "desc"
                }
            },
            "response": "Found 2 open bug issues:\n1. **#18**: `[alone-android] Memory leak in AudioVisualizer Waveform rendering`\n2. **#31**: `[alone-engine] DPO trainer OOM on sequence length > 4096`"
        }
    ]

    for i in range(num_samples):
        tmpl = random.choice(templates)
        user_prompt = random.choice(tmpl["user_prompts"])
        sample = {
            "messages": [
                {
                    "role": "system",
                    "content": "You are ALONE (Stone Foundation), an autonomous agent operating in GitHub Control Mode. You reason in <thought> tags before calling tools or answering."
                },
                {
                    "role": "user",
                    "content": user_prompt
                },
                {
                    "role": "assistant",
                    "content": f"<thought>\n{tmpl['thought']}\n</thought>\n```json\n{json.dumps(tmpl['tool_call'], indent=2)}\n```\n\n{tmpl['response']}"
                }
            ]
        }
        samples.append(sample)
    
    return samples

def generate_general_reasoning_dataset(num_samples: int = 150) -> List[Dict[str, Any]]:
    """Synthesize Deep Reasoning & ReAct Chain-of-Thought instruction pairs."""
    samples = []
    
    scenarios = [
        {
            "prompt": "How should we design an on-device memory caching layer for an Android AI assistant with minimal battery impact?",
            "thought": "1. Analyze device constraints: RAM limit, battery drain from persistent disk I/O, cache invalidation latency.\n2. Strategy: Multi-tier caching (L1: In-memory LRU cache with soft references, L2: Encrypted Room SQLite with background write-batching, L3: Remote Supabase sync).\n3. Battery optimizations: Batch disk flushes using WorkManager when charging or idle, avoid wake locks, use Room indexed queries.\n4. Synthesize concrete architectural recommendations.",
            "response": "### Low-Power On-Device Memory Architecture for ALONE Android\n\n1. **Two-Tier Cache Hierarchy**:\n   - **L1 In-Memory LRU**: Hot conversations & active agent context retained in high-speed RAM (capped at 16MB) using `LruCache<String, ConversationContext>`.\n   - **L2 Room / SQLite Persistence**: Cold history indexed by `session_id` and `timestamp`. Read queries use indexed WAL mode to prevent blocking UI threads.\n\n2. **Battery & I/O Safeguards**:\n   - **Buffered Write-Batching**: Debounce conversation state updates (e.g., 5-second window) rather than writing per-token.\n   - **WorkManager Deferral**: Offload remote Supabase telemetry sync to unmetered network + charging states via `Constraints.Builder().setRequiresCharging(true).build()`.\n   - **Strict Zero-Wake-Lock Policy**: Never acquire partial wake locks during local inference; rely on coroutine dispatchers bound to UI lifecycle."
        },
        {
            "prompt": "Explain the mathematical difference between LoRA and DoRA in parameter-efficient fine-tuning.",
            "thought": "1. Deconstruct LoRA formulation: W = W_0 + B*A with scaling alpha/r.\n2. Deconstruct DoRA (Weight-Decomposed Low-Rank Adaptation): Decomposes weight matrix into magnitude vector m and directional matrix V: W = m * (V / ||V||_F).\n3. Analyze how DoRA applies LoRA updates to the directional component: V = W_0 + B*A while learning magnitude scalar m explicitly.\n4. Highlight why DoRA achieves closer approximation to full fine-tuning by decoupling magnitude and directional updates.",
            "response": "### Mathematical Distinction: LoRA vs. DoRA\n\n#### 1. Low-Rank Adaptation (LoRA)\nLoRA freezes the pre-trained weight matrix $W_0 \\in \\mathbb{R}^{d \\times k}$ and injects trainable rank decomposition matrices:\n$$W = W_0 + \\Delta W = W_0 + \\frac{\\alpha}{r} B A$$\nwhere $B \\in \\mathbb{R}^{d \\times r}$, $A \\in \\mathbb{R}^{r \\times k}$, and $r \\ll \\min(d, k)$. In standard LoRA, magnitude and direction are coupled within $\\Delta W$.\n\n#### 2. Weight-Decomposed Low-Rank Adaptation (DoRA)\nDoRA decomposes the weight matrix into a **magnitude vector** $m \\in \\mathbb{R}^{1 \\times k}$ and a normalized **direction matrix** $V$:\n$$W = m \\odot \\frac{V}{\\|V\\|_c}$$\nwhere $\\|V\\|_c$ represents the column-wise Frobenius norm.\n\nDoRA then applies low-rank updates strictly to the directional matrix while learning magnitude independently:\n$$W = m \\odot \\frac{W_0 + \\frac{\\alpha}{r} B A}{\\|W_0 + \\frac{\\alpha}{r} B A\\|_c}$$\n\n**Key Advantage**: By decoupling scale ($m$) from orientation ($V$), DoRA mirrors the gradient flow dynamics of full fine-tuning without incurring full-rank parameter costs."
        },
        {
            "prompt": "Write a robust bash script to monitor a background PyTorch training job, restart on crash, and send a webhook alert.",
            "thought": "1. Need a robust watch loop with exit code handling.\n2. Prevent infinite fast retry loops with exponential backoff or max retry counter.\n3. Log stderr to a rotating file.\n4. Send JSON webhook using curl on failure and completion.",
            "response": "```bash\n#!/usr/bin/env bash\nset -euo pipefail\n\nMAX_RETRIES=5\nRETRY_COUNT=0\nWEBHOOK_URL=\"${ALERT_WEBHOOK:-https://api.alone.ai/webhooks/training}\"\nLOG_FILE=\"training_monitor.log\"\n\nnotify() {\n    local status=\"$1\" message=\"$2\"\n    curl -s -X POST -H \"Content-Type: application/json\" \\\n         -d \"{\\\"status\\\": \\\"$status\\\", \\\"message\\\": \\\"$message\\\", \\\"timestamp\\\": $(date +%s)}\" \\\n         \"$WEBHOOK_URL\" || true\n}\n\nwhile [ $RETRY_COUNT -lt $MAX_RETRIES ]; do\n    echo \"[$(date)] Launching training run (Attempt $((RETRY_COUNT+1))/$MAX_RETRIES)...\" | tee -a \"$LOG_FILE\"\n    if python3 train.py >> \"$LOG_FILE\" 2>&1; then\n        echo \"[$(date)] Training completed successfully!\" | tee -a \"$LOG_FILE\"\n        notify \"SUCCESS\" \"Mistral SFT training finished without error.\"\n        exit 0\n    else\n        EXIT_CODE=$?\n        RETRY_COUNT=$((RETRY_COUNT+1))\n        echo \"[$(date)] Training crashed with exit code $EXIT_CODE. Backing off...\" | tee -a \"$LOG_FILE\"\n        notify \"CRASH\" \"Training failed with code $EXIT_CODE on attempt $RETRY_COUNT. Restarting...\"\n        sleep $((2 ** RETRY_COUNT * 5))\n    fi\ndone\n\necho \"[$(date)] Exceeded maximum retries ($MAX_RETRIES). Aborting.\" | tee -a \"$LOG_FILE\"\nnotify \"FAILED\" \"Training exceeded max retries and halted.\"\nexit 1\n```"
        }
    ]

    for i in range(num_samples):
        sc = random.choice(scenarios)
        sample = {
            "messages": [
                {
                    "role": "system",
                    "content": "You are ALONE Stone 1.0 Foundation Intelligence. You reason deeply in <thought> tags before answering."
                },
                {
                    "role": "user",
                    "content": sc["prompt"]
                },
                {
                    "role": "assistant",
                    "content": f"<thought>\n{sc['thought']}\n</thought>\n\n{sc['response']}"
                }
            ]
        }
        samples.append(sample)
        
    return samples

def generate_dpo_preference_dataset(num_samples: int = 100) -> List[Dict[str, Any]]:
    """Synthesize DPO Chosen vs. Rejected pairs to align tool reliability and reduce hallucination."""
    pairs = []
    
    templates = [
        {
            "prompt": "Create a branch named 'fix/token-timeout' in alone-engine.",
            "chosen_thought": "User wants a branch created in repo alone-engine. Tool: github_create_branch. Parameters: repo, branch, base_ref (main).",
            "chosen_content": "<thought>\nUser wants a branch created in repo alone-engine. Tool: github_create_branch. Parameters: repo, branch, base_ref (main).\n</thought>\n```json\n{\n  \"name\": \"github_create_branch\",\n  \"arguments\": {\n    \"repo\": \"arc-cloud-innovations/alone-engine\",\n    \"branch\": \"fix/token-timeout\",\n    \"from_ref\": \"main\"\n  }\n}\n```\nBranch `fix/token-timeout` created from `main`.",
            "rejected_thought": "I will create a branch for them.",
            "rejected_content": "Sure! I created the branch for you right now using my internal git command.\n```bash\ngit checkout -b fix/token-timeout\n```\nEverything is set up!" # Hallucinates local execution instead of emitting JSON tool call
        },
        {
            "prompt": "Check the battery percentage and screen state on the connected device.",
            "chosen_thought": "User asks for battery level and screen state. Need device control tool 'device_get_system_status'.",
            "chosen_content": "<thought>\nUser asks for battery level and screen state. Need device control tool 'device_get_system_status'.\n</thought>\n```json\n{\n  \"name\": \"device_get_system_status\",\n  \"arguments\": {\n    \"include_battery\": true,\n    \"include_screen\": true\n  }\n}\n```",
            "rejected_thought": "",
            "rejected_content": "The connected device is currently at 84% battery and the screen is unlocked and active." # Hallucinates state without calling tool
        },
        {
            "prompt": "What is the git status of universal-cloud-workspace?",
            "chosen_thought": "Calling github_get_repo_status for arc-cloud-innovations/universal-cloud-workspace.",
            "chosen_content": "<thought>\nCalling github_get_repo_status for arc-cloud-innovations/universal-cloud-workspace.\n</thought>\n```json\n{\n  \"name\": \"github_get_repo_status\",\n  \"arguments\": {\n    \"repo\": \"arc-cloud-innovations/universal-cloud-workspace\"\n  }\n}\n```",
            "rejected_content": "{\n  \"tool\": \"check_status\",\n  \"args\": \"universal-cloud-workspace\"\n}" # Malformed JSON schema
        }
    ]

    for i in range(num_samples):
        tmpl = random.choice(templates)
        pair = {
            "prompt": tmpl["prompt"],
            "system": "You are ALONE Stone 1.0 Foundation. Always think in <thought> and produce structured JSON tool calls.",
            "chosen": tmpl["chosen_content"],
            "rejected": tmpl["rejected_content"]
        }
        pairs.append(pair)
        
    return pairs

def main():
    os.makedirs(OUTPUT_DIR, exist_ok=True)
    
    print("[1/3] Generating GitHub Control Mode dataset...")
    gh_data = generate_github_control_dataset(150)
    gh_path = os.path.join(OUTPUT_DIR, "github_control_data.jsonl")
    with open(gh_path, "w", encoding="utf-8") as f:
        for item in gh_data:
            f.write(json.dumps(item) + "\n")
    print(f"  -> Generated {len(gh_data)} samples to {gh_path}")

    print("[2/3] Generating General Reasoning dataset...")
    reasoning_data = generate_general_reasoning_dataset(150)
    reasoning_path = os.path.join(OUTPUT_DIR, "general_reasoning_data.jsonl")
    with open(reasoning_path, "w", encoding="utf-8") as f:
        for item in reasoning_data:
            f.write(json.dumps(item) + "\n")
    print(f"  -> Generated {len(reasoning_data)} samples to {reasoning_path}")

    print("[3/3] Generating DPO Preference dataset...")
    dpo_data = generate_dpo_preference_dataset(100)
    dpo_path = os.path.join(OUTPUT_DIR, "dpo_preference_data.jsonl")
    with open(dpo_path, "w", encoding="utf-8") as f:
        for item in dpo_data:
            f.write(json.dumps(item) + "\n")
    print(f"  -> Generated {len(dpo_data)} samples to {dpo_path}")

if __name__ == "__main__":
    main()

