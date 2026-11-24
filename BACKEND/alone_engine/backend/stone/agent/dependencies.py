"""
Stone 5.0 - Step Dependencies & DAG Resolver
============================================
Resolves step prerequisites, dependencies, and topological ordering (Section 9).
"""

from typing import List, Set, Dict, Optional
from backend.stone.agent.schemas import AgentStep


class DependencyResolver:
    """Validates and checks prerequisite completion for plan steps."""

    @classmethod
    def are_dependencies_met(cls, step: AgentStep, completed_step_ids: Set[str]) -> bool:
        """Returns True if all steps in depends_on have been completed."""
        if not step.depends_on:
            return True
        return all(dep_id in completed_step_ids for dep_id in step.depends_on)
