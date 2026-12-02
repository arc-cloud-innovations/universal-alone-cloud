"""ALONE GAI 1.0 (GitHub Automation Intelligence) Configuration.
Houses model definitions, tool registries, supported languages, dataset schemas,
and evaluation thresholds.
"""

from typing import Dict, Any, List
from enum import Enum
from pydantic import BaseModel, Field

class GAILanguage(str, Enum):
    PYTHON = "Python"
    KOTLIN = "Kotlin"
    SWIFT = "Swift"
    DART = "Dart"
    TYPESCRIPT = "TypeScript"
    JAVASCRIPT = "JavaScript"
    RUST = "Rust"

class GAIToolName(str, Enum):
    GET_REPOSITORY = "get_repository"
    LIST_REPOSITORY_FILES = "list_repository_files"
    READ_FILE = "read_file"
    CREATE_FILE = "create_file"
    UPDATE_FILE = "update_file"
    DELETE_FILE = "delete_file"
    CREATE_BRANCH = "create_branch"
    CREATE_COMMIT = "create_commit"
    COMPARE_COMMITS = "compare_commits"
    CREATE_PULL_REQUEST = "create_pull_request"
    RUN_WORKFLOW = "run_workflow"
    GET_WORKFLOW_STATUS = "get_workflow_status"

class GAICapability(str, Enum):
    REPOSITORY_INTELLIGENCE = "repository_intelligence"
    GITHUB_OPERATION_INTELLIGENCE = "github_operation_intelligence"
    SOFTWARE_ENGINEERING_INTELLIGENCE = "software_engineering_intelligence"
    PLANNING_INTELLIGENCE = "planning_intelligence"
    VERIFICATION_RECOVERY_INTELLIGENCE = "verification_recovery_intelligence"

class GAIMistralModelConfig(BaseModel):
    key: str
    name: str
    base_model_id: str
    params: str
    context_window: int
    primary_role: str
    recommended_lora_r: int = 32
    recommended_lora_alpha: int = 64

SUPPORTED_GAI_MODELS: Dict[str, GAIMistralModelConfig] = {
    "codestral-22b": GAIMistralModelConfig(
        key="codestral-22b",
        name="ALONE GAI Codestral 22B",
        base_model_id="mistralai/Codestral-22B-v0.1",
        params="22B",
        context_window=32768,
        primary_role="Primary code synthesis, multi-file refactoring, atomic Git diffs",
        recommended_lora_r=32,
        recommended_lora_alpha=64
    ),
    "mistral-nemo-12b": GAIMistralModelConfig(
        key="mistral-nemo-12b",
        name="ALONE GAI NeMo 12B",
        base_model_id="mistralai/Mistral-Nemo-Instruct-2407",
        params="12B",
        context_window=131072,
        primary_role="Repository architecture indexing, long-context dependency analysis",
        recommended_lora_r=32,
        recommended_lora_alpha=64
    ),
    "mistral-7b-v0.3": GAIMistralModelConfig(
        key="mistral-7b-v0.3",
        name="ALONE GAI 7B Instruct v0.3",
        base_model_id="mistralai/Mistral-7B-Instruct-v0.3",
        params="7.3B",
        context_window=32768,
        primary_role="Tool calling, operation classification, fast cloud dispatch",
        recommended_lora_r=16,
        recommended_lora_alpha=32
    ),
    "ministral-8b": GAIMistralModelConfig(
        key="ministral-8b",
        name="ALONE GAI Ministral 8B Edge",
        base_model_id="mistralai/Ministral-8B-Instruct-2410",
        params="8B",
        context_window=32768,
        primary_role="On-device edge inference, fast parameter validation",
        recommended_lora_r=16,
        recommended_lora_alpha=32
    )
}

# Structured 12-Tool Registry with Input/Output schemas & required permissions
GAI_TOOL_REGISTRY: Dict[str, Dict[str, Any]] = {
    GAIToolName.GET_REPOSITORY.value: {
        "description": "Retrieve metadata, default branch, language, and topics of an authorized repository.",
        "parameters": {"owner": "string", "repo": "string"},
        "required_permission": "metadata:read"
    },
    GAIToolName.LIST_REPOSITORY_FILES.value: {
        "description": "Explore repository directory tree recursively to identify structure.",
        "parameters": {"owner": "string", "repo": "string", "path": "string", "ref": "string"},
        "required_permission": "contents:read"
    },
    GAIToolName.READ_FILE.value: {
        "description": "Read decoded contents of a source code file or configuration artifact.",
        "parameters": {"owner": "string", "repo": "string", "path": "string", "ref": "string"},
        "required_permission": "contents:read"
    },
    GAIToolName.CREATE_FILE.value: {
        "description": "Create a new file with commit message.",
        "parameters": {"owner": "string", "repo": "string", "path": "string", "content": "string", "message": "string", "branch": "string"},
        "required_permission": "contents:write"
    },
    GAIToolName.UPDATE_FILE.value: {
        "description": "Update an existing source file preserving unmodified code blocks.",
        "parameters": {"owner": "string", "repo": "string", "path": "string", "content": "string", "sha": "string", "message": "string", "branch": "string"},
        "required_permission": "contents:write"
    },
    GAIToolName.DELETE_FILE.value: {
        "description": "Delete a file from an authorized repository branch.",
        "parameters": {"owner": "string", "repo": "string", "path": "string", "sha": "string", "message": "string", "branch": "string"},
        "required_permission": "contents:write",
        "requires_approval": True
    },
    GAIToolName.CREATE_BRANCH.value: {
        "description": "Create a new isolated feature branch from base branch or commit SHA.",
        "parameters": {"owner": "string", "repo": "string", "branch_name": "string", "from_sha": "string"},
        "required_permission": "contents:write"
    },
    GAIToolName.CREATE_COMMIT.value: {
        "description": "Create an atomic multi-file Git commit using Git Database trees and blobs.",
        "parameters": {"owner": "string", "repo": "string", "branch": "string", "message": "string", "files": "list"},
        "required_permission": "contents:write"
    },
    GAIToolName.COMPARE_COMMITS.value: {
        "description": "Compare differences between two commit SHAs or branches.",
        "parameters": {"owner": "string", "repo": "string", "base": "string", "head": "string"},
        "required_permission": "contents:read"
    },
    GAIToolName.CREATE_PULL_REQUEST.value: {
        "description": "Create a pull request with structured change breakdown and test evidence.",
        "parameters": {"owner": "string", "repo": "string", "title": "string", "head": "string", "base": "string", "body": "string"},
        "required_permission": "pull_requests:write"
    },
    GAIToolName.RUN_WORKFLOW.value: {
        "description": "Trigger an authorized GitHub Actions CI/CD workflow dispatch.",
        "parameters": {"owner": "string", "repo": "string", "workflow_id": "string", "ref": "string", "inputs": "dict"},
        "required_permission": "actions:write"
    },
    GAIToolName.GET_WORKFLOW_STATUS.value: {
        "description": "Check the run status and conclusion of a GitHub Actions workflow.",
        "parameters": {"owner": "string", "repo": "string", "run_id": "integer"},
        "required_permission": "actions:read"
    }
}

