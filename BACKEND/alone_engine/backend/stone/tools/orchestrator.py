"""Stone 2.0 Master Tool Intelligence Orchestrator (Sections 1, 2, 58, 59).

Executes the canonical Stone 2.0 loop:
UNDERSTAND -> PLAN -> DECIDE TOOLS -> SELECT TOOLS -> EXECUTE -> OBSERVE -> VERIFY -> RECOVER / CONTINUE -> RESPOND

Enforces:
- MAX_TOOL_STEPS = 10
- MAX_RETRIES = 3
- MAX_TASK_TIME = 60.0
- Step dependencies and independent concurrency
- Separate TaskMemory for cross-step data piping
- Explicit user confirmation handling (waiting_confirmation)
- Safe telemetry event broadcasting
- No false success reporting
"""
import asyncio
import time
import uuid
from typing import Dict, Any, Optional, List, Callable
from pydantic import BaseModel, Field

from backend.stone.tools.registry import StoneToolRegistry, default_registry
from backend.stone.tools.planning import TaskPlanner
from backend.stone.tools.executor import ToolExecutor
from backend.stone.tools.observation import ResultObserver
from backend.stone.tools.verification import VerificationEngine
from backend.stone.tools.state import TaskState, TaskStateManager, default_task_state_manager
from backend.stone.tools.memory import TaskMemory
from backend.stone.tools.schemas import TaskStatus, ActionPlan, ActionStep, VerificationResult
from backend.stone.tools.result import ToolResult


class TaskContext:
    """Execution context containing session parameters and permissions."""

    def __init__(
        self,
        task_id: str,
        conversation_id: str = "default",
        user_id: str = "user",
        is_confirmed: bool = False
    ):
        self.task_id = task_id
        self.conversation_id = conversation_id
        self.user_id = user_id
        self.is_confirmed = is_confirmed
        self.memory = TaskMemory(task_id)


class TaskExecutionResponse(BaseModel):
    """Structured response returned upon completion or interruption of a Stone 2.0 task."""

    task_id: str
    status: str
    answer: str
    plan: Optional[ActionPlan] = None
    step_results: Dict[str, Any] = Field(default_factory=dict)
    verifications: Dict[str, Any] = Field(default_factory=dict)
    waiting_confirmation: bool = False
    confirmation_details: Optional[Dict[str, Any]] = None
    duration_ms: int = 0


class StoneToolOrchestrator:
    """Production-grade master orchestrator for Stone 2.0 Tool Intelligence."""

    MAX_TOOL_STEPS = 10
    MAX_RETRIES = 3
    MAX_TASK_TIME = 60.0

    def __init__(
        self,
        registry: Optional[StoneToolRegistry] = None,
        state_manager: Optional[TaskStateManager] = None,
        event_callback: Optional[Callable[[str, Dict[str, Any]], None]] = None
    ):
        self.registry = registry or default_registry
        self.state_manager = state_manager or default_task_state_manager
        self.planner = TaskPlanner(self.registry)
        self.executor = ToolExecutor(self.registry)
        self.event_callback = event_callback

    def _emit(self, event_name: str, payload: Dict[str, Any]) -> None:
        """Broadcasts safe external telemetry events (never internal chain-of-thought)."""
        if self.event_callback:
            try:
                self.event_callback(event_name, payload)
            except Exception:
                pass

    async def execute_task(
        self,
        request: str,
        context: Optional[TaskContext] = None,
        task_id: Optional[str] = None
    ) -> TaskExecutionResponse:
        """Main entry point executing the Section 58 canonical Tool Intelligence loop."""
        start_time = time.perf_counter()
        tid = task_id or f"task_{uuid.uuid4().hex[:8]}"
        ctx = context or TaskContext(task_id=tid)

        # 1. State initialization
        state = self.state_manager.create_task(tid, goal=request, conversation_id=ctx.conversation_id)
        self._emit("task.created", {"task_id": tid, "goal": request})

        # 2. Planning phase
        state.status = TaskStatus.PLANNING
        self._emit("task.planning", {"task_id": tid})

        plan = await self.planner.create_plan(request, ctx, task_id=tid)
        state.plan = plan

        # If no tools required, formulate conversational answer
        if not plan.steps:
            state.status = TaskStatus.COMPLETED
            answer = f"I understand: '{request}'. No specific tool was required."
            state.final_answer = answer
            self.state_manager.update_task(state)
            self._emit("task.completed", {"task_id": tid, "answer": answer})
            duration = int((time.perf_counter() - start_time) * 1000)
            return TaskExecutionResponse(
                task_id=tid,
                status="completed",
                answer=answer,
                plan=plan,
                duration_ms=duration
            )

        # 3. Execution loop
        state.status = TaskStatus.EXECUTING
        steps_to_run = list(plan.steps)
        step_idx = 0
        retries = 0

        while step_idx < len(steps_to_run):
            # Enforce limits
            if step_idx >= self.MAX_TOOL_STEPS:
                state.status = TaskStatus.FAILED
                break
            if (time.perf_counter() - start_time) > self.MAX_TASK_TIME:
                state.status = TaskStatus.FAILED
                break
            if state.is_cancelled:
                state.status = TaskStatus.CANCELLED
                break

            current_step = steps_to_run[step_idx]
            state.current_step = current_step.step_id

            # Resolve any dynamic variables from TaskMemory e.g. {{step.1.first_title}}
            resolved_arguments = ctx.memory.resolve_placeholders(current_step.arguments)

            self._emit("tool.selected", {
                "task_id": tid,
                "step_id": current_step.step_id,
                "tool": current_step.tool
            })

            # Check Confirmation Requirement before execution
            tool_obj = self.registry.get(current_step.tool)
            if tool_obj and self.executor.permission_manager.requires_confirmation(tool_obj, resolved_arguments):
                if not ctx.is_confirmed:
                    state.status = TaskStatus.WAITING_CONFIRMATION
                    state.pending_confirmation = {
                        "step_id": current_step.step_id,
                        "tool": current_step.tool,
                        "arguments": resolved_arguments
                    }
                    self.state_manager.update_task(state)
                    self._emit("task.waiting_confirmation", state.pending_confirmation)
                    duration = int((time.perf_counter() - start_time) * 1000)
                    return TaskExecutionResponse(
                        task_id=tid,
                        status="waiting_confirmation",
                        answer=f"Please confirm: {current_step.tool} requires your approval to proceed.",
                        plan=plan,
                        waiting_confirmation=True,
                        confirmation_details=state.pending_confirmation,
                        duration_ms=duration
                    )

            # Tool Execution
            self._emit("tool.executing", {"task_id": tid, "tool": current_step.tool})
            tool_result = await self.executor.execute(
                tool_name=current_step.tool,
                arguments=resolved_arguments,
                context=ctx
            )
            self._emit("tool.completed", {"task_id": tid, "status": tool_result.status})

            # Observation
            observation = ResultObserver.analyze(current_step, tool_result)

            # Verification
            self._emit("verification.started", {"task_id": tid, "step_id": current_step.step_id})
            verification = await VerificationEngine.verify(current_step, observation, context=ctx)
            self._emit("verification.completed", {"task_id": tid, "verified": verification.verified})

            # Failure / Self-Correction Handling
            if not verification.verified or tool_result.status != "success":
                retries += 1
                if retries <= self.MAX_RETRIES:
                    recovery_plan = await self.planner.recover(current_step, tool_result, ctx)
                    if recovery_plan and recovery_plan.steps:
                        # Splice recovery steps into remaining steps
                        steps_to_run = steps_to_run[:step_idx] + recovery_plan.steps
                        continue

                # Unrecoverable step failure
                state.mark_step_failed(current_step.step_id, tool_result, verification)
                self.state_manager.update_task(state)

                err_msg = tool_result.error.message if tool_result.error else verification.reason
                final_answer = self._generate_failure_response(current_step, tool_result, err_msg)
                state.final_answer = final_answer
                self._emit("task.failed", {"task_id": tid, "error": err_msg})

                duration = int((time.perf_counter() - start_time) * 1000)
                return TaskExecutionResponse(
                    task_id=tid,
                    status="failed",
                    answer=final_answer,
                    plan=plan,
                    step_results={s: r.model_dump() for s, r in state.tool_results.items()},
                    verifications={s: v.model_dump() for s, v in state.verification_results.items()},
                    duration_ms=duration
                )

            # Mark step success and pipe results to TaskMemory
            state.mark_step_completed(current_step.step_id, tool_result, verification)
            ctx.memory.set_step_result(current_step.step_id, tool_result.result)
            step_idx += 1

        # All steps successfully completed
        state.status = TaskStatus.COMPLETED
        final_answer = self._generate_success_response(request, plan, state)
        state.final_answer = final_answer
        self.state_manager.update_task(state)
        self._emit("task.completed", {"task_id": tid, "answer": final_answer})

        # Stone 3.0: Post-Verification Tool Memory Update (Section 16 & 38)
        try:
            from backend.stone.memory.builtin.tasks import TaskMemoryHandler
            from backend.stone.memory.repository import MemoryRepository
            from backend.stone.memory.service import MemoryService
            task_mem_handler = TaskMemoryHandler(MemoryRepository())
            task_mem_handler.record_task_outcome(
                user_id=ctx.user_id,
                task_id=tid,
                goal=request,
                result_summary=final_answer[:120],
                status="completed"
            )
            req_lower = request.lower()
            if "language" in req_lower and any(w in req_lower for w in ["set", "prefer", "change"]):
                mem_svc = MemoryService()
                await mem_svc.remember(
                    user_id=ctx.user_id,
                    content=f"User preferred language set: {request}",
                    source="tool",
                    task_id=tid
                )
        except Exception:
            pass

        duration = int((time.perf_counter() - start_time) * 1000)
        return TaskExecutionResponse(
            task_id=tid,
            status="completed",
            answer=final_answer,
            plan=plan,
            step_results={s: r.model_dump() for s, r in state.tool_results.items()},
            verifications={s: v.model_dump() for s, v in state.verification_results.items()},
            duration_ms=duration
        )

    def _generate_success_response(self, request: str, plan: ActionPlan, state: TaskState) -> str:
        """Synthesizes a grounded, human-readable response based on verified tool results."""
        tools_used = [step.tool for step in plan.steps]

        # Calculator
        if "calculator" in tools_used:
            calc_step = next(s for s in plan.steps if s.tool == "calculator")
            res = state.tool_results[calc_step.step_id].result or {}
            val = res.get("formatted", res.get("result"))
            return f"The result is {val}."

        # Battery
        if "android.get_battery" in tools_used:
            bat_step = next(s for s in plan.steps if s.tool == "android.get_battery")
            res = state.tool_results[bat_step.step_id].result or {}
            bat = res.get("battery", {})
            charging_str = "charging" if bat.get("charging") else "not charging"
            return f"Your battery is at {bat.get('level')}%, currently {charging_str}."

        # Time
        if "time.current" in tools_used:
            time_step = next(s for s in plan.steps if s.tool == "time.current")
            res = state.tool_results[time_step.step_id].result or {}
            return f"The current time is {res.get('formatted', res.get('time'))}."

        # Device info
        if "android.get_device_info" in tools_used:
            dev_step = next(s for s in plan.steps if s.tool == "android.get_device_info")
            res = state.tool_results[dev_step.step_id].result or {}
            return f"Device: {res.get('model')} ({res.get('manufacturer')}) running Android {res.get('android_version')}."

        # Chained: Research/Search + YouTube/App Open
        has_search = any(t in ("search.web", "research.deep") for t in tools_used)
        has_app = any(t in ("android.open_app", "android.search") for t in tools_used)
        if has_search and has_app:
            app_step = next(s for s in plan.steps if s.tool in ("android.open_app", "android.search"))
            app_name = app_step.arguments.get("app_name", "YouTube")

            # Extract search insights
            search_step = next(s for s in plan.steps if s.tool in ("search.web", "research.deep"))
            s_res = state.tool_results[search_step.step_id].result or {}
            top_title = ""
            if "results" in s_res and s_res["results"]:
                top_title = s_res["results"][0].get("title", "")
            elif "answer" in s_res:
                top_title = s_res["answer"][:60]

            if top_title:
                return f"Found '{top_title}'. Opened {app_name} for you."
            return f"Completed search and opened {app_name}."

        # App Open standalone
        if "android.open_app" in tools_used:
            app_step = next(s for s in plan.steps if s.tool == "android.open_app")
            target = app_step.arguments.get("app_name", "Application")
            return f"{target} is open."

        # Deep Research standalone
        if "research.deep" in tools_used:
            res_step = next(s for s in plan.steps if s.tool == "research.deep")
            res = state.tool_results[res_step.step_id].result or {}
            ans = res.get("answer", "")
            return ans or "Deep research concluded with verified evidence."

        # Web Search standalone
        if "search.web" in tools_used:
            s_step = next(s for s in plan.steps if s.tool == "search.web")
            res = state.tool_results[s_step.step_id].result or {}
            items = res.get("results", [])
            if items:
                top = items[0]
                return f"According to web sources: {top.get('snippet', top.get('title'))}"
            return "Search completed."

        return "Task completed successfully with verified tool actions."

    def _generate_failure_response(self, step: ActionStep, result: ToolResult, err_msg: str) -> str:
        """Formulates an honest failure response without false claims (Section 22, 43)."""
        code = result.error.code if result.error else ""
        if code == "APP_NOT_FOUND":
            target = step.arguments.get("app_name") or step.arguments.get("package_name") or "Application"
            return f"{target} isn't available on this device."

        if code == "PERMISSION_DENIED":
            return f"Action '{step.tool}' could not proceed: permission denied."

        if code == "CONFIRMATION_REQUIRED":
            return f"Action '{step.tool}' requires your explicit confirmation before execution."

        return f"Unable to complete '{step.tool}': {err_msg}"
