"""Research Stopping Controller for Stone Research Core 1.1 (Section 20).

Enforces adaptive termination criteria based on objective fulfillment, claim consensus,
contradiction resolution, diminishing informational return, and resource limits.
"""
from typing import Dict, Any, Tuple, Optional
from backend.stone.core.research_state import ResearchState
from backend.stone.core.research_limits import ResearchLimits


class StoppingDecision:
    def __init__(self, should_stop: bool, reason: str):
        self.should_stop = should_stop
        self.reason = reason


class StoppingController:
    """Evaluates whether to terminate research iterations or proceed."""

    def __init__(self, limits: Optional[ResearchLimits] = None):
        self.limits = limits or ResearchLimits()

    def should_stop(
        self,
        objectives_covered: bool = False,
        evidence_count: int = 0,
        unresolved_contradictions: int = 0,
        iteration: int = 1,
        sources_found: int = 0,
    ) -> Tuple[bool, str]:
        """Convenience method checking termination criteria directly."""
        if iteration >= self.limits.max_iterations:
            return True, f"Reached maximum iteration cap ({self.limits.max_iterations})."
        if sources_found >= self.limits.max_sources:
            return True, f"Reached maximum allowed sources ({self.limits.max_sources})."
        if objectives_covered and evidence_count >= 2 and unresolved_contradictions == 0:
            return True, "Core objectives covered with corroborated evidence and zero contradictions."
        return False, "Proceeding with next research cycle."

    @classmethod
    def evaluate(
        cls,
        state: ResearchState,
        limits: Optional[ResearchLimits] = None,
        new_evidence_count: int = 1
    ) -> StoppingDecision:
        lim = limits or ResearchLimits()
        # 1. Hard limits
        if state.iteration >= limits.max_iterations:
            return StoppingDecision(True, f"Reached maximum allowed iterations ({limits.max_iterations}).")

        if len(state.sources) >= limits.max_sources:
            return StoppingDecision(True, f"Reached maximum allowed sources ({limits.max_sources}).")

        if len(state.completed_queries) >= limits.max_searches:
            return StoppingDecision(True, f"Reached maximum search query cap ({limits.max_searches}).")

        # 2. Diminishing returns: no new evidence produced in current iteration
        if state.iteration > 1 and new_evidence_count == 0:
            return StoppingDecision(True, "Search saturation reached; no additional factual evidence discovered.")

        # 3. Quick depth condition
        if state.research_depth == "quick" and len(state.evidence) >= 1:
            return StoppingDecision(True, "Quick research mode satisfied with initial evidence.")

        # 4. Standard depth satisfaction
        unique_domains = {s.domain for s in state.sources if not s.is_duplicate and s.domain}
        unresolved_conflicts = [c for c in state.contradictions if c.resolution == "needs_more_research"]

        if (
            len(state.evidence) >= 4
            and len(unique_domains) >= 2
            and not unresolved_conflicts
            and not state.research_gaps
        ):
            return StoppingDecision(True, "Objectives satisfied with multi-source consensus and no contradictions.")

        return StoppingDecision(False, "Additional research iterations required.")
