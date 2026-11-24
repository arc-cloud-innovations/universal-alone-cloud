from typing import List, Dict, Any
from pydantic import BaseModel


class ChangeStep(BaseModel):
    file_path: str
    action: str  # "modify", "create", "test"
    description: str


class ChangePlan(BaseModel):
    request: str
    target_subsystem: str
    steps: List[ChangeStep]
    tests_to_run: List[str]
    rationale: str


class ChangePlanner:
    """Plans minimal, targeted source modifications complying with ALONE development rules."""

    @staticmethod
    def create_plan(request: str, analysis: Dict[str, Any]) -> ChangePlan:
        subsystem = analysis.get("subsystem", "command")
        relevant_files = analysis.get("relevant_files", [])

        steps = []
        for f in relevant_files:
            steps.append(ChangeStep(
                file_path=f,
                action="modify" if not f.startswith("tests/") else "test",
                description=f"Update {f} to incorporate requested {subsystem} functionality."
            ))

        tests = [f for f in relevant_files if f.startswith("tests/")]
        if not tests:
            tests = ["tests/unit/test_router.py"]

        return ChangePlan(
            request=request,
            target_subsystem=subsystem,
            steps=steps,
            tests_to_run=tests,
            rationale=analysis.get("rationale", "Standard targeted update")
        )
