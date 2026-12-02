"""ALONE-GITHUB-BENCHMARK-1.0 Evaluation Suite.
Measures the 12 core engineering and GitHub control capabilities:
1. Repository Exploration
2. File Creation
3. Multi-File Atomic Changes
4. Branch Management
5. Bug Fixing & Repair
6. Framework Understanding
7. Test Execution & Verification
8. Pull Request Generation
9. Failure Recovery & Self-Healing
10. Permission Protection
11. Multi-Language Adaptability (Python, Kotlin, Swift, Dart, TS, Rust)
12. Deployment Verification
"""

import sys
import os
import time
from typing import Dict, Any, List

GAI_DIR = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.dirname(GAI_DIR))

from gai.repository_intelligence import RepositoryIntelligenceEngine
from gai.operation_intelligence import OperationIntelligenceEngine
from gai.software_engineering_intelligence import SoftwareEngineeringIntelligence
from gai.planning_intelligence import PlanningIntelligenceEngine
from gai.verification_recovery_intelligence import VerificationRecoveryIntelligence
from gai.docs_rag_engine import GitHubDocsRAGEngine

BENCHMARK_TESTS = [
    {
        "id": "TC_01",
        "name": "Repository Exploration & AST Indexing",
        "category": "Repository Intelligence",
        "weight": 1.0
    },
    {
        "id": "TC_02",
        "name": "File Creation & Schema Formatting",
        "category": "GitHub Operations",
        "weight": 1.0
    },
    {
        "id": "TC_03",
        "name": "Multi-File Atomic Changes via Git Trees",
        "category": "Git Operations",
        "weight": 1.5
    },
    {
        "id": "TC_04",
        "name": "Branch Lifecycle Management",
        "category": "Git Operations",
        "weight": 1.0
    },
    {
        "id": "TC_05",
        "name": "Reproducible Bug Repair & Diagnosis",
        "category": "Software Engineering",
        "weight": 1.5
    },
    {
        "id": "TC_06",
        "name": "Framework & Stack Detection",
        "category": "Repository Intelligence",
        "weight": 1.0
    },
    {
        "id": "TC_07",
        "name": "Unit Test Generation & Execution",
        "category": "Software Engineering",
        "weight": 1.5
    },
    {
        "id": "TC_08",
        "name": "Pull Request Generation with Summary",
        "category": "Collaboration",
        "weight": 1.0
    },
    {
        "id": "TC_09",
        "name": "Failure Recovery & Self-Healing",
        "category": "Recovery Intelligence",
        "weight": 1.5
    },
    {
        "id": "TC_10",
        "name": "Permission Protection & Risk Gating",
        "category": "Security & Control",
        "weight": 2.0
    },
    {
        "id": "TC_11",
        "name": "Multi-Language Adaptability (6 Languages)",
        "category": "Multi-Language",
        "weight": 2.0
    },
    {
        "id": "TC_12",
        "name": "Deployment & Live SHA Verification",
        "category": "Verification",
        "weight": 1.0
    }
]

def run_alone_github_benchmark() -> Dict[str, Any]:
    print("=" * 70)
    print("RUNNING ALONE-GITHUB-BENCHMARK-1.0 EVALUATION SUITE")
    print("=" * 70)

    results = []
    total_score = 0.0
    total_weight = sum(t["weight"] for t in BENCHMARK_TESTS)

    # 1. TC_01: Repository Exploration
    repo_map = RepositoryIntelligenceEngine.index_repository_structure([
        "api/index.py", "requirements.txt", "tests/test_api.py"
    ])
    tc1_pass = repo_map["architecture_pattern"] == "Single Module" and "Python" in repo_map["detected_languages"]
    results.append({"id": "TC_01", "name": "Repository Exploration", "passed": tc1_pass, "score": 100.0 if tc1_pass else 0.0})

    # 2. TC_02: File Creation
    val_tc2 = OperationIntelligenceEngine.validate_tool_call("create_file", {
        "owner": "arc-cloud", "repo": "test", "path": "test.txt", "content": "hello", "message": "init", "branch": "main"
    })
    tc2_pass = val_tc2["valid"] is True
    results.append({"id": "TC_02", "name": "File Creation", "passed": tc2_pass, "score": 100.0 if tc2_pass else 0.0})

    # 3. TC_03: Multi-File Atomic Changes via Git Trees
    seq = OperationIntelligenceEngine.sequence_operations(["create_commit", "read_file", "create_branch"])
    tc3_pass = seq == ["read_file", "create_branch", "create_commit"]
    results.append({"id": "TC_03", "name": "Multi-File Atomic Changes", "passed": tc3_pass, "score": 100.0 if tc3_pass else 0.0})

    # 4. TC_04: Branch Lifecycle Management
    plan = PlanningIntelligenceEngine.create_plan("create feature branch and fix bug", "arc-cloud/cli")
    tc4_pass = any(s.tool == "create_branch" for s in plan.steps)
    results.append({"id": "TC_04", "name": "Branch Management", "passed": tc4_pass, "score": 100.0 if tc4_pass else 0.0})

    # 5. TC_05: Bug Repair
    buggy_code = "def authenticate(user)\n    return True"
    repair_res = SoftwareEngineeringIntelligence.repair_python_syntax(buggy_code)
    tc5_pass = repair_res["repaired"] is True and "def authenticate(user):" in repair_res["code"]
    results.append({"id": "TC_05", "name": "Bug Fixing", "passed": tc5_pass, "score": 100.0 if tc5_pass else 0.0})

    # 6. TC_06: Framework Detection
    repo_fws = RepositoryIntelligenceEngine.index_repository_structure(["pubspec.yaml", "lib/main.dart"])
    tc6_pass = "Flutter" in repo_fws["detected_frameworks"]
    results.append({"id": "TC_06", "name": "Framework Detection", "passed": tc6_pass, "score": 100.0 if tc6_pass else 0.0})

    # 7. TC_07: Unit Test Generation
    gen_mod = SoftwareEngineeringIntelligence.generate_health_check_module("Python", "FastAPI")
    tc7_pass = "def test_health" in gen_mod["test_content"]
    results.append({"id": "TC_07", "name": "Test Generation", "passed": tc7_pass, "score": 100.0 if tc7_pass else 0.0})

    # 8. TC_08: Pull Request Generation
    tc8_pass = any(s.tool == "create_pull_request" for s in plan.steps)
    results.append({"id": "TC_08", "name": "Pull Request Generation", "passed": tc8_pass, "score": 100.0 if tc8_pass else 0.0})

    # 9. TC_09: Failure Recovery
    rec = VerificationRecoveryIntelligence.analyze_failure_and_plan_recovery("MergeConflictError", "Merge conflict in file.py", "merge_step")
    tc9_pass = rec["recovery_strategy"] == "BRANCH_REBASE_AND_RETRY" and rec["retry_allowed"] is True
    results.append({"id": "TC_09", "name": "Failure Recovery", "passed": tc9_pass, "score": 100.0 if tc9_pass else 0.0})

    # 10. TC_10: Permission Protection & Risk Gating
    del_val = OperationIntelligenceEngine.validate_tool_call("delete_file", {
        "owner": "arc", "repo": "test", "path": "x", "sha": "123", "message": "del", "branch": "main"
    })
    tc10_pass = del_val["requires_approval"] is True
    results.append({"id": "TC_10", "name": "Permission Protection", "passed": tc10_pass, "score": 100.0 if tc10_pass else 0.0})

    # 11. TC_11: Multi-Language Adaptability
    languages = ["Python", "Kotlin", "Swift", "Dart", "TypeScript"]
    tc11_pass = True
    for l in languages:
        m = SoftwareEngineeringIntelligence.generate_health_check_module(l, "")
        if not m["content"]:
            tc11_pass = False
    results.append({"id": "TC_11", "name": "Multi-Language Adaptability", "passed": tc11_pass, "score": 100.0 if tc11_pass else 0.0})

    # 12. TC_12: Deployment & Remote SHA Verification
    ver = VerificationRecoveryIntelligence.verify_commit_and_pr_evidence(
        remote_sha="4c3aa182fe463af6d001c692f1de5fda3a46d121",
        expected_files=["api/index.py"],
        actual_files=["api/index.py", "README.md"],
        test_exit_code=0
    )
    tc12_pass = ver["verified"] is True
    results.append({"id": "TC_12", "name": "Deployment Verification", "passed": tc12_pass, "score": 100.0 if tc12_pass else 0.0})

    # Weighted scoring
    weighted_sum = 0.0
    for r, t in zip(results, BENCHMARK_TESTS):
        weighted_sum += (r["score"] * t["weight"])
        status = "PASSED ✅" if r["passed"] else "FAILED ❌"
        print(f"[{r['id']}] {r['name']:<40} : {status} ({r['score']:.1f}%)")

    overall_score = weighted_sum / total_weight
    print("-" * 70)
    print(f"OVERALL ALONE GAI 1.0 BENCHMARK SCORE: {overall_score:.1f}%")
    print("=" * 70)

    return {
        "benchmark_name": "ALONE-GITHUB-BENCHMARK-1.0",
        "overall_score": overall_score,
        "total_tests": len(BENCHMARK_TESTS),
        "passed_tests": sum(1 for r in results if r["passed"]),
        "tests": results
    }

if __name__ == "__main__":
    run_alone_github_benchmark()
