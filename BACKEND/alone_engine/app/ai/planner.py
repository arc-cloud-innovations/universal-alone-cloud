"""
ALONE Task Planner
==================
Decomposes complex user requests into adaptive plans following the OBSERVE -> PLAN -> ACTION -> VERIFY loop.
"""

import uuid
import json
from typing import Dict, Any, List, Optional
from app.ai.schemas import TaskPlan, PrimitiveAction, ActionType, IntentType, RiskLevel
from app.ai.stone_client import stone_client, REASONING_MODEL
from app.ai.prompt_manager import PLANNER_PROMPT_TEMPLATE
from app.utils.logger import get_logger

logger = get_logger("ai.planner")


class Plan:
    """Legacy plan representation for CommandRouter and test suites."""
    def __init__(self, tool_name: Optional[str] = None, parameters: Optional[Dict[str, Any]] = None, reasoning: str = ""):
        self.tool_name = tool_name
        self.parameters = parameters or {}
        self.reasoning = reasoning

    def has_action(self) -> bool:
        return bool(self.tool_name)


class TaskPlanner:
    """Generates structured, validated plans for multi-step tasks."""

    def __init__(self, ai_provider: Optional[Any] = None, tool_registry: Optional[Any] = None):
        self.ai_provider = ai_provider
        self.tool_registry = tool_registry

    def create_plan(
        self,
        command: Optional[str] = None,
        intent: Optional[IntentType] = None,
        context: Optional[Dict[str, Any]] = None,
        risk_level: RiskLevel = RiskLevel.LOW,
        requires_confirmation: bool = False,
        user_input: Optional[str] = None,
        system_context: Optional[Any] = None,
        context_str: Optional[str] = None,
        **kwargs
    ) -> Any:
        """Decomposes a user command into an adaptive TaskPlan or Plan."""
        cmd = command or user_input or ""
        lower = cmd.lower()

        if user_input is not None:
            # Deterministic mapping for CommandRouter
            if "ram" in lower:
                return Plan(tool_name="get_ram", reasoning="RAM status requested")
            if "os" in lower or "operating system" in lower or "system" in lower or "cpu" in lower:
                return Plan(tool_name="get_system_info", reasoning="System OS query")
            if lower.startswith("open "):
                app_name = cmd[5:].strip()
                return Plan(tool_name="open_app", parameters={"app_name": app_name}, reasoning=f"Opening {app_name}")
            if "running" in lower and "app" in lower:
                return Plan(tool_name="get_running_apps", reasoning="Listing running applications")
            return Plan(tool_name=None, reasoning="No specific tool action identified")

        task_id = f"task_{uuid.uuid4().hex[:8]}"


        # Fast heuristic plan for single app launches
        if intent == IntentType.OPEN_APPLICATION or lower.startswith("open "):
            target = command[5:].strip()
            actions = [
                PrimitiveAction(type=ActionType.OPEN_APPLICATION, target=target),
                PrimitiveAction(type=ActionType.VERIFY, condition=f"{target} is frontmost")
            ]
            return TaskPlan(
                task_id=task_id,
                intent=IntentType.OPEN_APPLICATION,
                risk_level=RiskLevel.LOW,
                requires_confirmation=False,
                description=f"Launch application {target}",
                actions=actions
            )

        # Fast heuristic plan for simple web navigation / search
        if intent == IntentType.SEARCH_WEB or ("search" in lower and "youtube" in lower):
            search_query = command.replace("search for", "").replace("search", "").strip()
            actions = [
                PrimitiveAction(type=ActionType.OPEN_APPLICATION, target="Google Chrome"),
                PrimitiveAction(type=ActionType.OPEN_URL, target="https://www.youtube.com"),
                PrimitiveAction(type=ActionType.OBSERVE),
                PrimitiveAction(type=ActionType.FIND, target="Search"),
                PrimitiveAction(type=ActionType.CLICK, target="Search"),
                PrimitiveAction(type=ActionType.TYPE, text=search_query),
                PrimitiveAction(type=ActionType.KEYPRESS, key="Return"),
                PrimitiveAction(type=ActionType.WAIT, value=2),
                PrimitiveAction(type=ActionType.OBSERVE),
                PrimitiveAction(type=ActionType.VERIFY, condition="search_results_visible")
            ]
            return TaskPlan(
                task_id=task_id,
                intent=IntentType.SEARCH_WEB,
                risk_level=RiskLevel.LOW,
                requires_confirmation=False,
                description=f"Search YouTube for {search_query}",
                actions=actions
            )

        # Mistral LLM cognitive decomposition for arbitrary complex multi-step tasks
        try:
            env = context.get("active_environment", {})
            prompt = PLANNER_PROMPT_TEMPLATE.format(
                command=command,
                active_app=env.get("active_application", "Desktop"),
                window_title=env.get("window_title", ""),
                platform="macOS",
                screen_bounds=json.dumps(env.get("screen", {}))
            )

            resp = stone_client.generate_chat_sync(
                messages=[{"role": "user", "content": prompt}],
                model=REASONING_MODEL,
                temperature=0.1,
                max_tokens=800,
                response_format={"type": "json_object"}
            )

            data = resp if isinstance(resp, dict) else json.loads(resp)

            raw_actions = data.get("actions", [])
            parsed_actions: List[PrimitiveAction] = []
            for act in raw_actions:
                act_type_str = act.get("type", "OBSERVE").upper()
                try:
                    act_type = ActionType[act_type_str]
                except KeyError:
                    act_type = ActionType.OBSERVE

                parsed_actions.append(PrimitiveAction(
                    type=act_type,
                    target=act.get("target"),
                    text=act.get("text"),
                    key=act.get("key"),
                    direction=act.get("direction"),
                    amount=act.get("amount"),
                    condition=act.get("condition")
                ))

            return TaskPlan(
                task_id=data.get("task_id", task_id),
                intent=intent,
                risk_level=risk_level,
                requires_confirmation=requires_confirmation,
                description=data.get("description", f"Plan for {command}"),
                actions=parsed_actions,
                clarification_question=data.get("clarification_question")
            )
        except Exception as e:
            logger.warning(f"Mistral dynamic planner fallback: {e}")
            return TaskPlan(
                task_id=task_id,
                intent=intent,
                risk_level=risk_level,
                requires_confirmation=requires_confirmation,
                description=command,
                actions=[PrimitiveAction(type=ActionType.OBSERVE)]
            )

    def plan(
        self,
        command: str,
        intent_res: Optional[Any] = None,
        reasoning_res: Optional[Any] = None,
        context: Optional[Dict[str, Any]] = None
    ) -> TaskPlan:
        """Synchronous wrapper for plan generation."""
        intent_val = intent_res.intent if intent_res else IntentType.MULTI_STEP_TASK
        if reasoning_res and hasattr(reasoning_res, "risk_level"):
            risk = reasoning_res.risk_level
            req_conf = getattr(reasoning_res, "requires_confirmation", False)
        elif isinstance(reasoning_res, dict):
            risk = reasoning_res.get("risk_level", RiskLevel.LOW)
            req_conf = reasoning_res.get("requires_confirmation", False)
        else:
            risk = RiskLevel.LOW
            req_conf = False
        ctx = context or {}

        try:
            import asyncio
            loop = asyncio.get_event_loop()
            if loop.is_running():
                # Fallback to deterministic fast heuristics when running inside an existing loop
                task_id = f"task_{uuid.uuid4().hex[:8]}"
                lower = command.lower()
                if "chrome" in lower or "open" in lower:
                    target = command.replace("open", "").replace("launch", "").strip() or "Google Chrome"
                    return TaskPlan(
                        task_id=task_id,
                        intent=intent_val,
                        risk_level=risk,
                        requires_confirmation=req_conf,
                        description=f"Open {target}",
                        actions=[
                            PrimitiveAction(type=ActionType.OPEN_APPLICATION, target=target),
                            PrimitiveAction(type=ActionType.VERIFY, condition=f"{target} is active")
                        ]
                    )
                return TaskPlan(
                    task_id=task_id,
                    intent=intent_val,
                    risk_level=risk,
                    requires_confirmation=req_conf,
                    description=command,
                    actions=[PrimitiveAction(type=ActionType.OBSERVE)]
                )
            return loop.run_until_complete(
                self.create_plan(command, intent_val, ctx, risk, req_conf)
            )
        except Exception:
            task_id = f"task_{uuid.uuid4().hex[:8]}"
            return TaskPlan(
                task_id=task_id,
                intent=intent_val,
                risk_level=risk,
                requires_confirmation=req_conf,
                description=command,
                actions=[PrimitiveAction(type=ActionType.OBSERVE)]
            )


task_planner = TaskPlanner()

# Backward compatibility aliases
Planner = TaskPlanner

