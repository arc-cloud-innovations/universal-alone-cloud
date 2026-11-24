"""
ALONE — Core Brain Orchestrator
The master orchestration, control, memory, security, and task management engine of ALONE.
Coordinates Mistral AI cognition with Device Agents, Universal UI, and Security Policies.
"""

from typing import Dict, Any, Optional
from app.ai.brain import MistralBrain
from app.core.task_manager import TaskManager, TaskStatus
from app.core.context_manager import ContextManager
from app.core.capability_manager import CapabilityManager
from app.core.tool_registry import ToolRegistry
from app.core.device_manager import DeviceManager
from app.core.device_router import DeviceRouter
from app.core.notification_manager import NotificationManager
from app.core.scheduler import Scheduler
from app.core.event_bus import get_event_bus, Events
from app.ai.schemas import TaskPlan, PrimitiveAction, ExecutionResult, RiskLevel
from app.utils.logger import get_logger

logger = get_logger("core.brain")


class AloneBrain:
    """Master orchestrator binding Mistral LLM intelligence to local and cross-device execution."""

    _instance: Optional["AloneBrain"] = None

    def __init__(self):
        self.ai = MistralBrain.get_instance()
        self.task_manager = TaskManager.get_instance()
        self.context_manager = ContextManager.get_instance()
        self.capability_manager = CapabilityManager.get_instance()
        self.tool_registry = ToolRegistry.get_instance()
        self.device_manager = DeviceManager.get_instance()
        self.device_router = DeviceRouter.get_instance()
        self.notification_manager = NotificationManager.get_instance()
        self.scheduler = Scheduler.get_instance()
        self.bus = get_event_bus()

        # Wire local device execution to native MacOSAgent
        try:
            from agents.macos.macos_agent import MacOSAgent
            macos_agent = MacOSAgent()
            self.device_router.set_local_executor(lambda act: macos_agent.execute_action(act))
        except Exception as e:
            logger.warning(f"Could not initialize native MacOSAgent: {e}")

        # Connect scheduler execution back to this brain
        self.scheduler.set_executor(lambda cmd: self.process_command(cmd))
        self.scheduler.start()

        logger.info("AloneBrain master orchestrator initialized.")

    @classmethod
    def get_instance(cls) -> "AloneBrain":
        if cls._instance is None:
            cls._instance = cls()
        return cls._instance

    def process_command(self, user_command: str, device_id: str = "macbook-01") -> Dict[str, Any]:
        """Executes the complete ALONE intelligence loop for a user utterance."""
        logger.info(f"AloneBrain processing command: '{user_command}' for device: {device_id}")

        # 1. Create Task Record
        task = self.task_manager.create_task(user_command, device=device_id)
        self.context_manager.set_active_task(task.task_id)

        try:
            # 2. Understand & Contextualize
            self.task_manager.update_status(task.task_id, TaskStatus.UNDERSTANDING)
            ctx = self.context_manager.get_snapshot().model_dump()
            intent_res = self.ai.understand(user_command, ctx)

            # 3. Cognitive Reasoning & Safety Check
            reasoning_res = self.ai.reason(intent_res, ctx)
            if reasoning_res.requires_confirmation:
                self.task_manager.update_status(task.task_id, TaskStatus.WAITING_CONFIRMATION)
                self.notification_manager.notify_confirmation_required(intent_res.intent.value, user_command)
                return {
                    "task_id": task.task_id,
                    "status": "WAITING_CONFIRMATION",
                    "reasoning": reasoning_res.reasoning,
                    "response": f"This action requires confirmation: {reasoning_res.reasoning}"
                }

            # 4. Task Decomposition & Planning
            self.task_manager.update_status(task.task_id, TaskStatus.PLANNING)
            plan = self.ai.planner.plan(user_command, intent_res, reasoning_res, ctx)
            self.task_manager.attach_plan(task.task_id, plan)

            # 5. Execute Plan Actions
            self.task_manager.update_status(task.task_id, TaskStatus.EXECUTING)
            execution_results = {}
            overall_success = True

            for idx, action in enumerate(plan.actions):
                self.task_manager.step_action(task.task_id, idx, action)
                self.context_manager.record_action(action.type.value, action.target, action.parameters)

                # Route action to appropriate device/tool
                res = self.device_router.route_action(device_id, action)
                self.context_manager.record_result(action.type.value, res.success, res.data, res.error)

                execution_results[f"action_{idx}"] = res.model_dump()

                if not res.success:
                    logger.warning(f"Action {action.type.value} failed. Initiating recovery.")
                    self.task_manager.update_status(task.task_id, TaskStatus.RECOVERING, error=res.error)
                    recovery_actions = self.ai.plan_recovery(task.task_id, action, res, ctx)

                    recovered = False
                    for rec_act in recovery_actions:
                        rec_res = self.device_router.route_action(device_id, rec_act)
                        if rec_res.success:
                            recovered = True
                            break

                    if not recovered:
                        overall_success = False
                        self.task_manager.update_status(task.task_id, TaskStatus.FAILED, error=res.error)
                        break

            # 6. Synthesize Final Response
            if overall_success:
                self.task_manager.update_status(task.task_id, TaskStatus.COMPLETED)
                task.completion_summary = self.ai.generate_response(user_command, plan, execution_results, True)
                self.notification_manager.notify_task_completed(user_command)
            else:
                task.completion_summary = self.ai.generate_response(user_command, plan, execution_results, False)

            return {
                "task_id": task.task_id,
                "status": task.status.value,
                "response": task.completion_summary,
                "plan": plan.model_dump(),
                "results": execution_results
            }

        except Exception as e:
            logger.error(f"AloneBrain unhandled error: {e}", exc_info=True)
            self.task_manager.update_status(task.task_id, TaskStatus.FAILED, error=str(e))
            self.notification_manager.notify_task_failed(user_command, str(e))
            return {
                "task_id": task.task_id,
                "status": "FAILED",
                "response": f"I ran into an issue: {str(e)}"
            }
