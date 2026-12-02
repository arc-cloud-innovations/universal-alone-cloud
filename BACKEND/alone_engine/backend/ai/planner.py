"""AI Brain Task Planner for ALONE.

Routes multi-step decomposition tasks through ModelRouter, allowing local Ollama
models (e.g. mistral, llama3) or cloud fallback models to structure action sequences.
"""
import uuid
import logging
from typing import Any, Dict, List, Optional
from backend.ai.router.routing_policy import TaskType
from backend.ai.router.model_router import ModelRouter
from backend.ai.schemas import AgentStep

logger = logging.getLogger("alone.ai.planner")


class BrainPlanner:
    """Decomposes complex requests into structured execution plans via ModelRouter."""

    def __init__(self, router: Optional[ModelRouter] = None):
        self._router = router

    @property
    def router(self) -> ModelRouter:
        if self._router is None:
            from backend.ai.brain import AIBrain
            self._router = AIBrain.get_instance().router
        return self._router

    async def plan(
        self,
        command: str,
        context: Optional[Dict[str, Any]] = None,
        available_tools: Optional[List[str]] = None,
    ) -> Dict[str, Any]:
        """Generate a decomposed plan for a user command."""
        task_id = f"task_{uuid.uuid4().hex[:8]}"
        prompt = (
            f"Decompose the following command into step-by-step execution actions.\n"
            f"Task ID: {task_id}\n"
            f"Command: \"{command}\"\n"
            f"Context: {context or {}}\n"
            f"Available tools: {available_tools or []}\n"
            f"Provide a structured plan with actions, dependencies, and verification steps."
        )

        response = await self.router.generate(
            prompt=prompt,
            task_type=TaskType.PLANNING,
            system_prompt="You are ALONE's Task Planner. Break complex goals into clear, executable steps.",
            temperature=0.1,
        )

        return {
            "task_id": task_id,
            "command": command,
            "plan": response.content,
            "provider": response.provider_name,
            "model": response.model_name,
            "latency_ms": response.latency_ms,
        }


    def build_heuristic_plan(
        self,
        command: str,
        intent: str,
        parameters: Dict[str, Any],
    ) -> List[AgentStep]:
        """Produce structured AgentStep sequences for common multi-step tasks."""
        lower = command.lower().strip()
        steps: List[AgentStep] = []

        # Multi-step: Generic Open Application and Search in Application
        # Works for YouTube, Chrome, Google, Google Maps, Play Store, Spotify, etc.
        import re
        m1 = re.search(r"(?:open|launch|start|go to)\s+(.+?)\s+(?:and\s+|then\s+|to\s+)?(?:search(?: for)?|find|play|look for)\s+(.+)", command, re.IGNORECASE)
        m2 = re.search(r"(?:search(?: for)?|find|look for)\s+(.+?)\s+(?:on|using|via)\s+([a-zA-Z0-9\s]+)", command, re.IGNORECASE) or \
             re.search(r"(?:search(?: for)?|find|look for)\s+(.+?)\s+in\s+([a-zA-Z0-9\s]+)", command, re.IGNORECASE)
        m3 = re.search(r"^(?:google|youtube|spotify|chrome|play store)\s+search(?: for)?\s+(.+)", command, re.IGNORECASE)

        if m1 or m2 or m3 or (("open " in lower or "launch " in lower) and "search" in lower):
            if m1:
                app = m1.group(1).strip()
                query = m1.group(2).strip().rstrip(".! ")
            elif m2:
                query = m2.group(1).strip().rstrip(".! ")
                app = m2.group(2).strip()
            elif m3:
                query = m3.group(1).strip().rstrip(".! ")
                app = command.split()[0].title()
            else:
                app = parameters.get("application") or "YouTube"
                query = parameters.get("query") or "Telugu movies"

            clean_app = app.lower()
            if "youtube" in clean_app:
                app = "YouTube"
            elif "chrome" in clean_app:
                app = "Chrome"
            elif "spotify" in clean_app:
                app = "Spotify"
            elif "maps" in clean_app:
                app = "Google Maps"
            elif "play" in clean_app or "store" in clean_app:
                app = "Play Store"
            else:
                app = app.title()

            steps.append(
                AgentStep(
                    step_index=1,
                    description=f"Open {app} application",
                    tool="open_application",
                    parameters={"application": app},
                    expected_condition=f"{app} is frontmost",
                )
            )
            steps.append(
                AgentStep(
                    step_index=2,
                    description=f"Wait for {app} application to become ready",
                    tool="wait_for_application",
                    parameters={"application": app},
                    expected_condition=f"{app} is ready and responsive",
                )
            )
            steps.append(
                AgentStep(
                    step_index=3,
                    description="Observe current screen for search interface",
                    tool="observe_screen",
                    parameters={},
                    expected_condition="screen elements visible",
                )
            )
            steps.append(
                AgentStep(
                    step_index=4,
                    description=f"Locate search control in {app}",
                    tool="find_ui_element",
                    parameters={"target": "search"},
                    expected_condition="search control located",
                )
            )
            steps.append(
                AgentStep(
                    step_index=5,
                    description=f"Activate search control in {app}",
                    tool="activate_ui_element",
                    parameters={"target": "search"},
                    expected_condition="search input focused",
                )
            )
            steps.append(
                AgentStep(
                    step_index=6,
                    description=f"Enter search query '{query}'",
                    tool="type_text",
                    parameters={"text": query},
                    expected_condition=f"text '{query}' entered",
                )
            )
            steps.append(
                AgentStep(
                    step_index=7,
                    description="Submit search query",
                    tool="submit_search",
                    parameters={"query": query},
                    expected_condition="search query submitted",
                )
            )
            steps.append(
                AgentStep(
                    step_index=8,
                    description="Observe screen for search results",
                    tool="observe_screen",
                    parameters={},
                    expected_condition="results screen visible",
                )
            )
            steps.append(
                AgentStep(
                    step_index=9,
                    description=f"Verify search results for '{query}'",
                    tool="verify_search",
                    parameters={"query": query},
                    expected_condition=f"results for '{query}' verified",
                )
            )
            return steps

        # Single-step: Open application
        if intent == "application_control" or lower.startswith("open ") or lower.startswith("launch "):
            app_name = parameters.get("application") or command.split(" ", 1)[1].strip()
            steps.append(
                AgentStep(
                    step_index=1,
                    description=f"Launch application {app_name}",
                    tool="open_application",
                    parameters={"application": app_name},
                    expected_condition=f"{app_name} is frontmost",
                )
            )
            steps.append(
                AgentStep(
                    step_index=2,
                    description="Verify application opened",
                    tool="observe_screen",
                    parameters={},
                    expected_condition=f"{app_name} screen visible",
                )
            )
            return steps

        # Device control
        if intent == "device_control":
            feature = parameters.get("feature", "device")
            state = parameters.get("state", "toggle")
            tool_name = f"set_{feature}" if feature in ("wifi", "bluetooth", "flashlight") else "set_device_setting"
            steps.append(
                AgentStep(
                    step_index=1,
                    description=f"Set {feature} to {state}",
                    tool=tool_name,
                    parameters={"feature": feature, "state": state},
                    expected_condition=f"{feature} is {state}",
                )
            )
            return steps

        # Web search
        if intent == "web_search":
            query = parameters.get("query") or command.replace("search for", "").replace("search", "").strip()
            steps.append(
                AgentStep(
                    step_index=1,
                    description=f"Search web for {query}",
                    tool="search_web",
                    parameters={"query": query},
                    expected_condition="search results retrieved",
                )
            )
            return steps

        return steps

    async def build_model_plan(
        self,
        goal: str,
        intent: str,
        parameters: Dict[str, Any],
        available_tools: Optional[List[str]] = None,
        context: Optional[Dict[str, Any]] = None,
    ) -> List[AgentStep]:
        """Construct multi-step agent plan via heuristic or LLM decomposition."""
        heuristic = self.build_heuristic_plan(goal, intent, parameters)
        if heuristic:
            return heuristic

        # If complex/arbitrary goal, invoke ModelRouter
        if self.router:
            from backend.ai.prompts import MULTI_STEP_PLANNING_PROMPT
            import json
            try:
                prompt = MULTI_STEP_PLANNING_PROMPT.format(
                    goal=goal,
                    intent=intent,
                    available_tools=available_tools or [],
                    device_context=context or "None",
                )
                response = await self.router.generate(
                    prompt=prompt,
                    task_type=TaskType.PLANNING,
                    temperature=0.1,
                )
                data = json.loads(response.content)
                steps = []
                for s in data.get("steps", []):
                    from backend.ai.schemas import AgentStep
                    steps.append(
                        AgentStep(
                            step_index=int(s.get("step_index", len(steps) + 1)),
                            description=s.get("description", ""),
                            tool=s.get("tool", "observe_screen"),
                            parameters=s.get("parameters", {}),
                            expected_condition=s.get("expected_condition"),
                        )
                    )
                if steps:
                    return steps
            except Exception as e:
                logger.warning("LLM planning fallback: %s", e)

        from backend.ai.schemas import AgentStep
        return [
            AgentStep(
                step_index=1,
                description=f"Execute action for {goal}",
                tool="execute_generic_action",
                parameters={"command": goal},
                expected_condition="action completed",
            )
        ]


# Aliases for backward compatibility
TaskPlanner = BrainPlanner
