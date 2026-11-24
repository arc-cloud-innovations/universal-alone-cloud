"""
ALONE GitHub Universal Intelligence & Autonomous Agent Benchmark.
Evaluates the 3-Layer Architecture across all 10 Intelligence Strategies
and 5 High-Speed Execution Modes.
"""

import asyncio
import sys
import time
from typing import Any, Dict, List

# Ensure ALONE_INTELLIGENCE and BACKEND/alone_engine are on sys.path
import os
backend_path = os.path.abspath(os.path.join(os.path.dirname(__file__), "../../../BACKEND/alone_engine"))
intel_path = os.path.abspath(os.path.join(os.path.dirname(__file__), "../.."))
if backend_path not in sys.path:
    sys.path.insert(0, backend_path)
if intel_path not in sys.path:
    sys.path.insert(0, intel_path)

from integrations.github.intelligence.assistant_bridge import GitHubAssistantBridge
from cognitive_core.universal_understanding import UniversalUnderstandingEngine, CognitiveIntent, ExecutionMode


async def run_github_benchmark():
    print("=" * 72)
    print("ALONE High-Speed GitHub Universal Intelligence Benchmark")
    print("=" * 72)

    tests_run = 0
    tests_passed = 0

    def assert_test(name: str, passed: bool, detail: str = ""):
        nonlocal tests_run, tests_passed
        tests_run += 1
        if passed:
            tests_passed += 1
            print(f"[{tests_run:02d}] {name} ... ✅ PASSED {detail}")
        else:
            print(f"[{tests_run:02d}] {name} ... ❌ FAILED {detail}")

    # -------------------------------------------------------------------------
    # Strategy 1: Account Intelligence & Least-Privilege Identity
    # -------------------------------------------------------------------------
    t0 = time.time()
    acct = await GitHubAssistantBridge.get_account_intelligence_report("default_user")
    dt = (time.time() - t0) * 1000
    assert_test(
        "Strategy 1: Account Intelligence (Identity & Least-Privilege)",
        acct.get("success") is True and acct.get("owner") is not None,
        f"({dt:.1f}ms - Owner: {acct.get('owner')})"
    )

    # -------------------------------------------------------------------------
    # Strategy 2: Repository Intelligence (List Authorized Repositories)
    # -------------------------------------------------------------------------
    t0 = time.time()
    repos_res = await GitHubAssistantBridge.list_repositories("default_user")
    dt = (time.time() - t0) * 1000
    repos = repos_res.get("repositories", [])
    has_arc = any("arc-cloud" in r.get("name", "") for r in repos)
    assert_test(
        "Strategy 2: Repository Intelligence (Authorized Repo Discovery)",
        repos_res.get("success") is True and len(repos) >= 1 and has_arc,
        f"({dt:.1f}ms - Found {len(repos)} repos, arc-cloud present)"
    )

    # -------------------------------------------------------------------------
    # Strategy 3: Repository Metadata & Architecture Inspection
    # -------------------------------------------------------------------------
    t0 = time.time()
    insp = await GitHubAssistantBridge.inspect_repository("default_user", "arc-cloud-cli")
    dt = (time.time() - t0) * 1000
    arch = insp.get("architecture", {})
    assert_test(
        "Strategy 3: Repository Architecture (Framework & Language Discovery)",
        insp.get("success") is True and len(arch.get("detected_languages", [])) >= 1,
        f"({dt:.1f}ms - Languages: {', '.join(arch.get('detected_languages', []))})"
    )

    # -------------------------------------------------------------------------
    # Strategy 4: Git Intelligence (Recursive Tree & Directory Structure)
    # -------------------------------------------------------------------------
    t0 = time.time()
    tree = await GitHubAssistantBridge.get_repository_tree("default_user", "arc-cloud-cli", "main")
    dt = (time.time() - t0) * 1000
    assert_test(
        "Strategy 4: Git Intelligence (Recursive Tree Mapping)",
        tree.get("success") is True and tree.get("folder_count", 0) >= 0,
        f"({dt:.1f}ms - Total items: {tree.get('total_items', 0)})"
    )

    # -------------------------------------------------------------------------
    # Strategy 5: Git Branch Topology Intelligence
    # -------------------------------------------------------------------------
    t0 = time.time()
    branches = await GitHubAssistantBridge.list_branches("default_user", "arc-cloud-cli")
    dt = (time.time() - t0) * 1000
    b_list = branches.get("branches", [])
    assert_test(
        "Strategy 5: Git Branch Intelligence (Active Branch Resolution)",
        branches.get("success") is True and len(b_list) >= 1 and "main" in [b["name"] for b in b_list],
        f"({dt:.1f}ms - Branches: {[b['name'] for b in b_list][:3]})"
    )

    # -------------------------------------------------------------------------
    # Strategy 6: Issue Intelligence (Inspection & Listing)
    # -------------------------------------------------------------------------
    t0 = time.time()
    issues = await GitHubAssistantBridge.list_issues("default_user", "arc-cloud-cli")
    dt = (time.time() - t0) * 1000
    assert_test(
        "Strategy 6: Issue Intelligence (Issue Tracking & State)",
        issues.get("success") is True and isinstance(issues.get("issues"), list),
        f"({dt:.1f}ms - Total issues: {issues.get('total_issues')})"
    )

    # -------------------------------------------------------------------------
    # Strategy 7: Pull Request Intelligence (Inspection & Listing)
    # -------------------------------------------------------------------------
    t0 = time.time()
    prs = await GitHubAssistantBridge.list_pull_requests("default_user", "arc-cloud-cli")
    dt = (time.time() - t0) * 1000
    assert_test(
        "Strategy 7: Pull Request Intelligence (PR Lifecycle & Diff Mapping)",
        prs.get("success") is True and isinstance(prs.get("pull_requests"), list),
        f"({dt:.1f}ms - Total PRs: {prs.get('total_prs')})"
    )

    # -------------------------------------------------------------------------
    # Strategy 8: CI/CD Intelligence (GitHub Actions Workflow Inspection)
    # -------------------------------------------------------------------------
    t0 = time.time()
    wfs = await GitHubAssistantBridge.list_workflows_and_runs("default_user", "arc-cloud-cli")
    dt = (time.time() - t0) * 1000
    assert_test(
        "Strategy 8: CI/CD Intelligence (Actions Status & Workflow Runs)",
        wfs.get("success") is True and "recent_runs" in wfs,
        f"({dt:.1f}ms - Workflows: {wfs.get('total_workflows')})"
    )

    # -------------------------------------------------------------------------
    # Strategy 9: Security Intelligence & Ruleset Audit
    # -------------------------------------------------------------------------
    t0 = time.time()
    sec = await GitHubAssistantBridge.get_security_and_rulesets("default_user", "arc-cloud-cli")
    dt = (time.time() - t0) * 1000
    assert_test(
        "Strategy 9: Security Intelligence (Ruleset Audit & Branch Protection)",
        sec.get("success") is True and "summary" in sec,
        f"({dt:.1f}ms - Rulesets audited)"
    )

    # -------------------------------------------------------------------------
    # Strategy 10: Layer 3 Verification Gate (Branch Comparison & Diff Safety)
    # -------------------------------------------------------------------------
    t0 = time.time()
    verif = await GitHubAssistantBridge.verify_changes("default_user", "arc-cloud-cli", "main", "main")
    dt = (time.time() - t0) * 1000
    assert_test(
        "Strategy 10: Verification Gate (Diff Integrity & Safety Validation)",
        verif.get("success") is True and verif.get("status") in ("VERIFIED", "IDENTICAL"),
        f"({dt:.1f}ms - Status: {verif.get('status')})"
    )

    # -------------------------------------------------------------------------
    # High-Speed Execution Modes Classification Tests
    # -------------------------------------------------------------------------
    print("-" * 72)
    print("5 High-Speed Execution Modes Routing Benchmark:")

    # Mode 1: Instant Intelligence (<100ms, conceptual question, no tools)
    g1 = UniversalUnderstandingEngine.parse("What is a git branch?")
    assert_test(
        "Execution Mode 1: Instant Intelligence",
        g1.primary_intent == CognitiveIntent.GITHUB_TASK and g1.execution_mode == ExecutionMode.INSTANT and not g1.requires_tools,
        f"(Mode: {g1.execution_mode.value}, Depth: {g1.response_depth.value})"
    )

    # Mode 2: Fast Intelligence (<300ms, listings & metadata)
    g2 = UniversalUnderstandingEngine.parse("Show me all my repositories.")
    assert_test(
        "Execution Mode 2: Fast Intelligence",
        g2.primary_intent == CognitiveIntent.GITHUB_TASK and g2.execution_mode == ExecutionMode.FAST and g2.requires_tools,
        f"(Mode: {g2.execution_mode.value}, Needs Tools: {g2.requires_tools})"
    )

    # Mode 3: Reasoning Intelligence (<1s, architecture analysis & discovery)
    g3 = UniversalUnderstandingEngine.parse("Inspect my arc-cloud-cli repository.")
    assert_test(
        "Execution Mode 3: Reasoning Intelligence",
        g3.primary_intent == CognitiveIntent.GITHUB_TASK and g3.execution_mode == ExecutionMode.REASONING,
        f"(Mode: {g3.execution_mode.value}, Depth: {g3.response_depth.value})"
    )

    # Mode 4: Research Intelligence (deep codebase search & diagnostics)
    g4 = UniversalUnderstandingEngine.parse("Find bugs in my Android application codebase.")
    assert_test(
        "Execution Mode 4: Research Intelligence",
        g4.primary_intent == CognitiveIntent.GITHUB_TASK and g4.execution_mode == ExecutionMode.RESEARCH,
        f"(Mode: {g4.execution_mode.value}, Complexity: {g4.task_complexity})"
    )

    # Mode 5: Autonomous Agent Intelligence (planned multi-step code modification & PRs)
    g5 = UniversalUnderstandingEngine.parse("Create a branch called fix-ui and prepare pull request.")
    assert_test(
        "Execution Mode 5: Autonomous Agent Intelligence",
        g5.primary_intent == CognitiveIntent.GITHUB_TASK and g5.execution_mode == ExecutionMode.AUTONOMOUS,
        f"(Mode: {g5.execution_mode.value}, Complexity: {g5.task_complexity})"
    )

    print("=" * 72)
    print(f"Results: {tests_passed} / {tests_run} tests passed ({tests_passed / tests_run * 100:.1f}%)")
    print("=" * 72)

    return tests_passed == tests_run


if __name__ == "__main__":
    success = asyncio.run(run_github_benchmark())
    sys.exit(0 if success else 1)
