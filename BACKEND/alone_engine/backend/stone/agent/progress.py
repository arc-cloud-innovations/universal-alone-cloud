"""
Stone 5.0 - Agent User Progress Reporter
========================================
Generates clean, human-friendly status updates without leaking chain-of-thought (Section 32).
"""

from typing import Optional
from backend.stone.agent.schemas import AgentStep, AgentStatus
from backend.stone.agent.state import AgentState


class ProgressReporter:
    """Formats concise user-facing progress updates."""

    @classmethod
    def format_step_start(cls, step: AgentStep) -> str:
        """User-friendly message when a step begins."""
        return f"{step.description}..."

    @classmethod
    def format_step_success(cls, step: AgentStep) -> str:
        """User-friendly message when a step succeeds."""
        if step.action == "android.open_app":
            return f"{step.arguments.get('app_name', 'Application')} opened."
        if step.action == "android.search":
            return f"Searched for '{step.arguments.get('query')}'."
        if step.action == "vision.ground":
            return f"Selected {step.arguments.get('query')}."
        return f"{step.description} completed."

    @classmethod
    def format_final_response(cls, state: AgentState) -> str:
        """Final clean status response (Section 47)."""
        if state.status == AgentStatus.COMPLETED:
            if state.final_answer:
                return state.final_answer
            return f"Task completed: {state.objective.goal}."
        elif state.status == AgentStatus.CANCELLED:
            return state.final_answer or "Task was cancelled."
        elif state.status == AgentStatus.FAILED:
            return state.final_answer or "I couldn't complete the task."
        return "Task finished."
