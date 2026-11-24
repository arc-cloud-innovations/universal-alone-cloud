"""Capability 4 & Stage 5: Planning Intelligence Engine.
Converts complex user developer goals into dependency-aware DAG execution plans
with risk classification and step parallelization analysis.
"""

from typing import Dict, Any, List
from enum import Enum
from pydantic import BaseModel, Field
from .config import GAIToolName

class GAIRiskLevel(str, Enum):
    LOW = "LOW"
    MEDIUM = "MEDIUM"
    HIGH = "HIGH"
    CRITICAL = "CRITICAL"

class GAIDagStep(BaseModel):
    step_id: str
    name: str
    tool: str
    description: str
    dependencies: List[str] = Field(default_factory=list)
    can_run_parallel: bool = False
    requires_approval: bool = False

class GAIExecutionPlan(BaseModel):
    goal: str
    target_repository: str
    estimated_risk: GAIRiskLevel
    requires_approval: bool
    total_steps: int
    steps: List[GAIDagStep]

class PlanningIntelligenceEngine:
    """Plans multi-step GitHub development and automation tasks."""

    @classmethod
    def create_plan(cls, goal: str, target_repository: str) -> GAIExecutionPlan:
        g = goal.lower()
        steps: List[GAIDagStep] = []
        risk = GAIRiskLevel.LOW
        req_approval = False

        # Step 1: Always scan and read repository
        steps.append(GAIDagStep(
            step_id="step_1_inspect",
            name="Inspect Target Repository",
            tool=GAIToolName.GET_REPOSITORY.value,
            description=f"Retrieve metadata, default branch, and permissions for {target_repository}.",
            dependencies=[],
            can_run_parallel=True
        ))

        steps.append(GAIDagStep(
            step_id="step_2_explore_files",
            name="Explore Repository File Tree",
            tool=GAIToolName.LIST_REPOSITORY_FILES.value,
            description="Index directory structure, dependencies, and framework conventions.",
            dependencies=["step_1_inspect"],
            can_run_parallel=False
        ))

        # Check if modification or development task
        if any(k in g for k in ["fix", "add", "create", "implement", "update", "upgrade", "refactor"]):
            risk = GAIRiskLevel.MEDIUM
            branch_name = "alone/patch-" + goal.replace(" ", "-")[:20].lower()

            steps.append(GAIDagStep(
                step_id="step_3_create_branch",
                name="Create Feature Branch",
                tool=GAIToolName.CREATE_BRANCH.value,
                description=f"Provision branch '{branch_name}' isolated from main.",
                dependencies=["step_2_explore_files"],
                can_run_parallel=False
            ))

            steps.append(GAIDagStep(
                step_id="step_4_modify_code",
                name="Synthesize & Apply Code Changes",
                tool=GAIToolName.CREATE_COMMIT.value,
                description="Synthesize code changes and commit atomically to feature branch.",
                dependencies=["step_3_create_branch"],
                can_run_parallel=False
            ))

            steps.append(GAIDagStep(
                step_id="step_5_create_pr",
                name="Open Pull Request for Review",
                tool=GAIToolName.CREATE_PULL_REQUEST.value,
                description="Create Pull Request with structured changes, test results, and verification hash.",
                dependencies=["step_4_modify_code"],
                can_run_parallel=False
            ))

        if any(k in g for k in ["delete", "drop", "purge", "remove repo"]):
            risk = GAIRiskLevel.CRITICAL
            req_approval = True

        return GAIExecutionPlan(
            goal=goal,
            target_repository=target_repository,
            estimated_risk=risk,
            requires_approval=req_approval,
            total_steps=len(steps),
            steps=steps
        )

