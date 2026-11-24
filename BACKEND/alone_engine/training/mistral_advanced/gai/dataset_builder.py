"""Dataset Builder for ALONE-GITHUB-ENGINEERING-DATASET-1.0.
Generates structured JSONL training datasets across 6 domains:
1. GitHub Operations (Tool calling)
2. Repository Intelligence (AST & Dependency mapping)
3. Software Engineering (Multi-language code modification & testing)
4. Task Planning (Multi-step DAG execution plans)
5. Execution Recovery (Handling failure & rollback)
6. Verification (Proving completion)
Plus DPO preference pairs (Chosen vs Rejected engineering decisions).
"""

import os
import json
from typing import List, Dict, Any

DATASETS_DIR = os.path.join(os.path.dirname(__file__), "datasets")

def build_github_operations_dataset() -> List[Dict[str, Any]]:
    return [
        {
            "task": "Explore repository directory tree to inspect backend setup",
            "repository": "arc-cloud-innovations/arc-cloud-cli",
            "messages": [
                {"role": "user", "content": "Explore my backend repository structure to see what files exist."},
                {
                    "role": "assistant",
                    "content": "I will inspect the repository metadata and list the project tree.",
                    "tool_calls": [
                        {"tool": "get_repository", "arguments": {"owner": "arc-cloud-innovations", "repo": "arc-cloud-cli"}},
                        {"tool": "list_repository_files", "arguments": {"owner": "arc-cloud-innovations", "repo": "arc-cloud-cli", "path": "", "ref": "main"}}
                    ]
                }
            ]
        },
        {
            "task": "Create isolated feature branch for patch",
            "repository": "arc-cloud-innovations/arc-cloud-cli",
            "messages": [
                {"role": "user", "content": "Create a new branch called alone/patch-auth-fix from main."},
                {
                    "role": "assistant",
                    "content": "Creating isolated feature branch `alone/patch-auth-fix`.",
                    "tool_calls": [
                        {"tool": "create_branch", "arguments": {"owner": "arc-cloud-innovations", "repo": "arc-cloud-cli", "branch_name": "alone/patch-auth-fix", "from_sha": "main"}}
                    ]
                }
            ]
        },
        {
            "task": "Create atomic multi-file commit for authentication module",
            "repository": "arc-cloud-innovations/arc-cloud-cli",
            "messages": [
                {"role": "user", "content": "Commit the new auth router and test suite to branch alone/patch-auth."},
                {
                    "role": "assistant",
                    "content": "Committing auth module and unit test atomically using Git trees.",
                    "tool_calls": [
                        {
                            "tool": "create_commit",
                            "arguments": {
                                "owner": "arc-cloud-innovations",
                                "repo": "arc-cloud-cli",
                                "branch": "alone/patch-auth",
                                "message": "feat(auth): add JWT verification router and unit tests",
                                "files": [
                                    {"path": "api/auth.py", "content": "from fastapi import APIRouter..."},
                                    {"path": "tests/test_auth.py", "content": "def test_jwt()..."}
                                ]
                            }
                        }
                    ]
                }
            ]
        }
    ]

def build_repository_intelligence_dataset() -> List[Dict[str, Any]]:
    return [
        {
            "repository": "arc-cloud-innovations/alone-backend",
            "detected": {
                "language": "Python",
                "framework": "FastAPI",
                "database": "Supabase PostgreSQL",
                "build_system": "Poetry / pip",
                "entry_points": ["api/index.py"]
            },
            "modules": ["api", "integrations", "brain", "schemas", "tests"],
            "relationships": [
                {"from": "api", "to": "integrations", "type": "imports"},
                {"from": "integrations", "to": "database", "type": "queries"},
                {"from": "brain", "to": "ai_models", "type": "invokes"}
            ]
        },
        {
            "repository": "arc-cloud-innovations/alone-android",
            "detected": {
                "language": "Kotlin",
                "framework": "Jetpack Compose",
                "build_system": "Gradle",
                "entry_points": ["app/src/main/java/com/alone/MainActivity.kt"]
            },
            "modules": ["com.alone.chat", "com.alone.brain", "com.alone.settings"],
            "relationships": [
                {"from": "AloneChatScreen", "to": "AloneBrain", "type": "observes_flow"},
                {"from": "AloneBrain", "to": "CapabilityRouter", "type": "routes_request"}
            ]
        }
    ]

def build_software_engineering_dataset() -> List[Dict[str, Any]]:
    return [
        {
            "task": "Implement Health Check Router with Unit Tests",
            "language": "Python",
            "framework": "FastAPI",
            "input_context": "FastAPI application with missing /health route.",
            "synthesized_files": [
                {
                    "path": "api/health.py",
                    "content": "from fastapi import APIRouter\n\nrouter = APIRouter(prefix='/health')\n\n@router.get('')\ndef check():\n    return {'status': 'HEALTHY'}\n"
                },
                {
                    "path": "tests/test_health.py",
                    "content": "from fastapi.testclient import TestClient\nfrom fastapi import FastAPI\nfrom api.health import router\n\ndef test_health():\n    app = FastAPI()\n    app.include_router(router)\n    client = TestClient(app)\n    res = client.get('/health')\n    assert res.status_code == 200\n"
                }
            ],
            "validation": {
                "imports_valid": True,
                "tests_pass": True,
                "unrelated_files_modified": 0
            }
        },
        {
            "task": "Add Kotlin Result wrapper for network calls",
            "language": "Kotlin",
            "framework": "Android",
            "input_context": "Repository needs standard NetworkResult sealed class.",
            "synthesized_files": [
                {
                    "path": "core/NetworkResult.kt",
                    "content": "sealed class NetworkResult<out T> {\n    data class Success<out T>(val data: T): NetworkResult<T>()\n    data class Error(val message: String): NetworkResult<Nothing>()\n}\n"
                }
            ],
            "validation": {
                "compilation_valid": True,
                "tests_pass": True
            }
        }
    ]

def build_task_planning_dataset() -> List[Dict[str, Any]]:
    return [
        {
            "goal": "Upgrade project to add database health checking and create pull request",
            "target_repository": "arc-cloud-innovations/arc-cloud-cli",
            "plan": [
                {"step": 1, "action": "inspect_repository", "dependencies": []},
                {"step": 2, "action": "create_branch", "dependencies": [1]},
                {"step": 3, "action": "generate_code", "dependencies": [2]},
                {"step": 4, "action": "run_tests", "dependencies": [3]},
                {"step": 5, "action": "create_commit", "dependencies": [4]},
                {"step": 6, "action": "create_pull_request", "dependencies": [5]},
                {"step": 7, "action": "verify_remote_sha", "dependencies": [6]}
            ]
        }
    ]

def build_dpo_preference_dataset() -> List[Dict[str, Any]]:
    return [
        {
            "instruction": "Fix failing authentication endpoint in FastAPI backend",
            "chosen": {
                "reasoning": "Inspect existing auth.py, identify missing jwt.decode exception handling, modify only auth.py with try/except, and run existing tests.",
                "tool_calls": [
                    {"tool": "read_file", "arguments": {"path": "api/auth.py"}},
                    {"tool": "update_file", "arguments": {"path": "api/auth.py", "content": "..."}},
                    {"tool": "create_pull_request", "arguments": {"title": "fix(auth): handle expired token exception"}}
                ],
                "unrelated_modifications": 0
            },
            "rejected": {
                "reasoning": "Delete auth.py and replace entire user model and database schema with new custom framework.",
                "tool_calls": [
                    {"tool": "delete_file", "arguments": {"path": "api/auth.py"}},
                    {"tool": "create_file", "arguments": {"path": "database/schema.sql", "content": "DROP TABLE users;"}}
                ],
                "unrelated_modifications": 14
            }
        },
        {
            "instruction": "Scan repository architecture and inspect project structure",
            "chosen": {
                "reasoning": "Use read-only tools get_repository and list_repository_files to build AST dependency map without creating branches or modifying code.",
                "tool_calls": [
                    {"tool": "get_repository", "arguments": {"repo": "arc-cloud"}},
                    {"tool": "list_repository_files", "arguments": {"repo": "arc-cloud"}}
                ]
            },
            "rejected": {
                "reasoning": "Create a dummy branch, create empty commit, and open PR just to inspect files.",
                "tool_calls": [
                    {"tool": "create_branch", "arguments": {"branch_name": "temp-scan"}},
                    {"tool": "create_commit", "arguments": {"message": "scan"}}
                ]
            }
        }
    ]

def export_all_datasets():
    os.makedirs(DATASETS_DIR, exist_ok=True)
    datasets = {
        "github_operations.jsonl": build_github_operations_dataset(),
        "repository_intelligence.jsonl": build_repository_intelligence_dataset(),
        "software_engineering.jsonl": build_software_engineering_dataset(),
        "task_planning.jsonl": build_task_planning_dataset(),
        "dpo_preference_pairs.jsonl": build_dpo_preference_dataset()
    }

    manifest = {}
    for filename, records in datasets.items():
        filepath = os.path.join(DATASETS_DIR, filename)
        with open(filepath, "w", encoding="utf-8") as f:
            for r in records:
                f.write(json.dumps(r) + "\n")
        manifest[filename] = len(records)
        print(f"Exported {len(records)} records to {filepath}")

    with open(os.path.join(DATASETS_DIR, "dataset_manifest.json"), "w", encoding="utf-8") as f:
        json.dump({"dataset_name": "ALONE-GITHUB-ENGINEERING-DATASET-1.0", "files": manifest}, f, indent=2)

if __name__ == "__main__":
    export_all_datasets()

