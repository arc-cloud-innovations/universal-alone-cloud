"""
Stone 5.0 - Autonomous Agent Loop
=================================
Implements the central Stone 5.0 agent loop (Sections 1, 11, 66):
UNDERSTAND -> CONTEXT/MEMORY -> PLAN -> SAFETY -> TOOL -> EXECUTE -> OBSERVE -> VERIFY -> (NEXT STEP | RECOVER) -> COMPLETE.
"""

from typing import Optional
from backend.stone.agent.state import AgentState
from backend.stone.agent.schemas import AgentStatus
from backend.stone.agent.stopping import StoppingController
from backend.stone.agent.budgets import BudgetController
from backend.stone.agent.scheduler import StepScheduler
from backend.stone.agent.planner import AgentPlanner
from backend.stone.agent.permissions import AgentPermissionGuard
from backend.stone.agent.policy import AgentPolicyEngine
from backend.stone.agent.confirmation import ConfirmationManager
from backend.stone.agent.executor import AgentExecutor
from backend.stone.agent.observer import AgentObserver
from backend.stone.agent.verifier import AgentVerifier
from backend.stone.agent.recovery import AgentRecoveryEngine
from backend.stone.agent.checkpoints import CheckpointManager
from backend.stone.agent.progress import ProgressReporter
from backend.stone.agent.memory_adapter import AgentMemoryAdapter


class StoneAgentLoop:
    """The bounded, stateful execution loop for autonomous tasks."""

    def __init__(
        self,
        budget_controller: Optional[BudgetController] = None,
        checkpoint_manager: Optional[CheckpointManager] = None
    ):
        self.budget_controller = budget_controller or BudgetController()
        self.checkpoint_manager = checkpoint_manager or CheckpointManager()
        self.stopping_controller = StoppingController(self.budget_controller)

    async def run(self, state: AgentState) -> AgentState:
        """Runs the agent loop until completed, waiting confirmation, or stopped."""
        state.add_event("agent.created", f"Task initialized: {state.objective.goal}")

        # Check for ambiguity upfront (Section 8)
        if state.objective.is_ambiguous:
            state.status = AgentStatus.WAITING_CONFIRMATION
            state.waiting_confirmation = True
            state.confirmation_prompt = state.objective.ambiguity_reason
            state.add_event("agent.waiting_confirmation", state.confirmation_prompt)
            return state

        # Initial Plan Creation if empty
        if not state.plan:
            state.status = AgentStatus.PLANNING
            state.add_event("agent.planning", "Creating execution plan...")
            state.plan = AgentPlanner.create_initial_plan(state.objective)
            state.add_event("agent.plan_created", f"Generated plan with {len(state.plan)} steps.")

        while True:
            # Check stopping conditions
            should_stop, reason = self.stopping_controller.should_stop(state)
            if should_stop:
                break

            # Schedule next step
            step = StepScheduler.get_next_step(state)
            if not step:
                state.status = AgentStatus.COMPLETED
                break

            # Safety & Security Guard Check (Section 37 & 38)
            is_safe, sec_err = AgentPermissionGuard.validate_action_safety(step)
            if not is_safe:
                state.status = AgentStatus.FAILED
                state.final_answer = sec_err
                state.add_event("agent.failed", sec_err)
                break

            # Policy & Autonomy Check (Section 39)
            allowed, needs_confirm, policy_msg = AgentPolicyEngine.evaluate_step(step, state)
            if not allowed:
                state.status = AgentStatus.FAILED
                state.final_answer = policy_msg
                state.add_event("agent.failed", policy_msg)
                break

            if needs_confirm:
                ConfirmationManager.request_confirmation(state, step, policy_msg)
                break

            # Step Execution
            state.status = AgentStatus.EXECUTING
            step.status = "executing"
            state.add_event("agent.tool_executing", ProgressReporter.format_step_start(step), {"action": step.action})

            result = await AgentExecutor.execute_step(step, state)
            state.tool_results.append(result)

            # Observation
            state.status = AgentStatus.OBSERVING
            observation = await AgentObserver.observe(step, result, state)

            # Verification
            state.status = AgentStatus.VERIFYING
            verification = await AgentVerifier.verify(step, result, observation, state)

            if verification.success:
                step.status = "completed"
                state.completed_steps.append(step)
                state.add_event("agent.progress", ProgressReporter.format_step_success(step))
                state.current_step_index += 1
                self.checkpoint_manager.save_checkpoint(state)

                # If calculator or research, store final answer in state
                if step.action == "calculator" and result.get("success"):
                    d = result.get("data", {})
                    calc_val = d.get("result") if isinstance(d, dict) else d
                    if calc_val is None and isinstance(d, dict):
                        calc_val = d.get("value") or d.get("formatted")
                    state.final_answer = f"The result is {calc_val}."
                elif step.action in ["deep_research", "search.web"] and result.get("success"):
                    data = result.get("data", {})
                    state.final_answer = (data.get("findings") if isinstance(data, dict) else None) or (data.get("answer") if isinstance(data, dict) else None) or "Research completed."
            else:
                recovered, rec_msg = await AgentRecoveryEngine.handle_failure(step, state)
                if not recovered:
                    break
                self.checkpoint_manager.save_checkpoint(state)

        # Final response and memory recording
        if state.status == AgentStatus.COMPLETED:
            if not state.final_answer:
                state.final_answer = ProgressReporter.format_final_response(state)
            state.add_event("agent.completed", state.final_answer)
            await AgentMemoryAdapter.record_task_completion(state)

        return state
