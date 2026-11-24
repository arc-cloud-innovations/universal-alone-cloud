"""Task Planner for ALONE Cloud Automation & STONE Nexus.
Deconstructs natural-language commands into structured, executable plans
with assigned risk levels and required permissions.
"""

import re
import logging
from typing import Dict, Any, List, Optional
from .task_models import (
    TaskExecutionPlan, TaskPlanStep, TaskCategory, RiskLevel, ApprovalState
)

logger = logging.getLogger("alone.task_planner")


class TaskPlanner:
    """Plans structured execution sequences for cloud tasks."""

    @staticmethod
    def create_plan(
        description: str,
        category: Optional[str] = None,
        target_repo: Optional[str] = None,
        parameters: Optional[Dict[str, Any]] = None,
        require_approval_override: Optional[bool] = None
    ) -> TaskExecutionPlan:
        desc_lower = description.lower()
        params = parameters or {}

        # 1. Determine Category & Goal
        is_pr_flow = any(kw in desc_lower for kw in ["pull request", "pr", "fix", "patch", "commit", "create branch"])
        is_analysis_flow = any(kw in desc_lower for kw in ["analyze", "inspect", "audit", "scan", "check", "problems", "review"])
        is_research_flow = any(kw in desc_lower for kw in ["research", "investigate", "benchmark", "explore"])

        if is_pr_flow:
            cat = TaskCategory.PR_GENERATION
            strategy_slug = "github_fix_and_pr"
        elif is_analysis_flow:
            cat = TaskCategory.REPOSITORY_ANALYSIS
            strategy_slug = "github_repo_analysis"
        elif is_research_flow:
            cat = TaskCategory.DEEP_RESEARCH
            strategy_slug = "deep_research"
        else:
            cat = TaskCategory.GITHUB_AUTOMATION
            strategy_slug = "github_repo_analysis"

        steps: List[TaskPlanStep] = []
        overall_risk = RiskLevel.LOW
        requires_approval = False

        resolved_repo = target_repo or params.get("repository") or "arc-cloud-innovations/ALONE"

        # 2. Build Plan Steps according to Strategy
        if cat == TaskCategory.PR_GENERATION:
            overall_risk = RiskLevel.HIGH
            requires_approval = True if require_approval_override is None else require_approval_override

            steps = [
                TaskPlanStep(
                    step_number=1,
                    action="verify_github_access",
                    description=f"Verify GitHub App installation and repository permissions for '{resolved_repo}'",
                    risk_level=RiskLevel.LOW,
                    requires_approval=False,
                    parameters={"repository": resolved_repo},
                    expected_outcome="Confirmed read/write installation access to target repository"
                ),
                TaskPlanStep(
                    step_number=2,
                    action="analyze_repository_structure",
                    description=f"Scan project structure, dependencies, and identify code issues in '{resolved_repo}'",
                    risk_level=RiskLevel.LOW,
                    requires_approval=False,
                    parameters={"repository": resolved_repo},
                    expected_outcome="Generated list of diagnostic findings and prioritized bug fixes"
                ),
                TaskPlanStep(
                    step_number=3,
                    action="create_fix_branch",
                    description=f"Create a dedicated fix branch on '{resolved_repo}'",
                    risk_level=RiskLevel.MEDIUM,
                    requires_approval=requires_approval,
                    parameters={"repository": resolved_repo, "base_branch": "main"},
                    expected_outcome="Created isolated remote working branch"
                ),
                TaskPlanStep(
                    step_number=4,
                    action="apply_code_fixes",
                    description=f"Apply verified patches and bug fixes to target files in '{resolved_repo}'",
                    risk_level=RiskLevel.HIGH,
                    requires_approval=requires_approval,
                    parameters={"repository": resolved_repo},
                    expected_outcome="Applied clean code changes with zero syntax errors"
                ),
                TaskPlanStep(
                    step_number=5,
                    action="commit_and_push",
                    description=f"Commit verified changes with structured commit message to fix branch",
                    risk_level=RiskLevel.HIGH,
                    requires_approval=requires_approval,
                    parameters={"repository": resolved_repo},
                    expected_outcome="Pushed authenticated commit signed by ALONE Cloud Agent"
                ),
                TaskPlanStep(
                    step_number=6,
                    action="create_pull_request",
                    description=f"Open an official Pull Request with detailed summary, test evidence, and diffs",
                    risk_level=RiskLevel.HIGH,
                    requires_approval=requires_approval,
                    parameters={"repository": resolved_repo},
                    expected_outcome="Created active GitHub Pull Request ready for review"
                ),
                TaskPlanStep(
                    step_number=7,
                    action="verify_pull_request",
                    description=f"Independently verify GitHub Pull Request status and branch health via GitHub API",
                    risk_level=RiskLevel.LOW,
                    requires_approval=False,
                    parameters={"repository": resolved_repo},
                    expected_outcome="Verified pull request exists and is open on GitHub"
                )
            ]
        else:
            # Standard Repository Analysis / Audit
            overall_risk = RiskLevel.LOW
            requires_approval = False

            steps = [
                TaskPlanStep(
                    step_number=1,
                    action="verify_github_access",
                    description=f"Verify read access to repository '{resolved_repo}'",
                    risk_level=RiskLevel.LOW,
                    requires_approval=False,
                    parameters={"repository": resolved_repo},
                    expected_outcome="Confirmed installation access"
                ),
                TaskPlanStep(
                    step_number=2,
                    action="inspect_metadata_and_branches",
                    description=f"Inspect repository structure, default branch, recent commits and open PRs",
                    risk_level=RiskLevel.LOW,
                    requires_approval=False,
                    parameters={"repository": resolved_repo},
                    expected_outcome="Retrieved repository metadata and active branch list"
                ),
                TaskPlanStep(
                    step_number=3,
                    action="audit_source_code_and_deps",
                    description=f"Analyze source code health, dependencies, and security posture",
                    risk_level=RiskLevel.LOW,
                    requires_approval=False,
                    parameters={"repository": resolved_repo},
                    expected_outcome="Identified code quality metrics and potential improvements"
                ),
                TaskPlanStep(
                    step_number=4,
                    action="generate_audit_report",
                    description=f"Synthesize comprehensive repository audit report with prioritized recommendations",
                    risk_level=RiskLevel.LOW,
                    requires_approval=False,
                    parameters={"repository": resolved_repo},
                    expected_outcome="Structured report ready for user review and voice delivery"
                )
            ]

        req_permissions = ["contents:read", "metadata:read"]
        if requires_approval or cat == TaskCategory.PR_GENERATION:
            req_permissions.extend(["contents:write", "pull_requests:write"])

        return TaskExecutionPlan(
            goal=description,
            category=cat,
            strategy_slug=strategy_slug,
            strategy_version=1,
            steps=steps,
            required_integrations=["github"],
            required_permissions=req_permissions,
            overall_risk=overall_risk,
            requires_approval=requires_approval
        )

