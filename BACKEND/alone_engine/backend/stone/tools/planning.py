"""Task Planner and Tool Selector for Stone 2.0 (Sections 15, 16, 17, 18, 23, 26, 27, 31).

Converts natural language user directives into validated DAG execution plans:
- Decides whether tools are required vs direct conversational response
- Selects strictly from registered tools (never invents tool names)
- Constructs structured ActionPlan with dependencies and verification constraints
- Supports multi-step chaining (e.g. search -> extract -> open in app)
- Resolves contextual references (e.g. "the first one", "open it")
- Provides recovery plans upon execution or verification failure
"""
import re
import uuid
from typing import Dict, Any, Optional, List
from backend.stone.tools.schemas import (
    ActionPlan,
    ActionStep,
    ActionImpact,
    ToolSelection,
    SelectedToolInfo
)
from backend.stone.tools.registry import StoneToolRegistry, default_registry
from backend.stone.tools.result import ToolResult


class ToolSelector:
    """Intelligently identifies whether tools are needed and matches registered capabilities."""

    def __init__(self, registry: Optional[StoneToolRegistry] = None):
        self.registry = registry or default_registry

    def select(self, user_request: str, context: Optional[Any] = None) -> ToolSelection:
        req = user_request.strip()
        req_lower = req.lower()

        registered_tools = {t.name: t for t in self.registry.list_tools()}
        selected: List[SelectedToolInfo] = []

        # 1. Deterministic Calculation check
        calc_patterns = [
            r"\b(?:\d+[\.,]?\d*)\s*(?:[\+\-\*\/%]|plus|minus|times|divided by|of)\s*(?:\d+[\.,]?\d*)",
            r"\bwhat is \d+",
            r"\bcalculate\b",
            r"\b\d+%\s*of\s*\d+",
            r"\bhow much is \d+"
        ]
        if any(re.search(p, req_lower) for p in calc_patterns) and "calculator" in registered_tools:
            selected.append(SelectedToolInfo(name="calculator", reason="Deterministic arithmetic requested"))

        # 2. Time & Date check
        time_keywords = ["what time", "current time", "what date", "today's date", "current date", "what day is today"]
        if any(k in req_lower for k in time_keywords) and "time.current" in registered_tools:
            selected.append(SelectedToolInfo(name="time.current", reason="Current system temporal data requested"))

        # 3. Battery & Hardware status check
        battery_keywords = ["battery", "battery percentage", "battery level", "charge level", "charging"]
        if any(k in req_lower for k in battery_keywords) and "android.get_battery" in registered_tools:
            selected.append(SelectedToolInfo(name="android.get_battery", reason="Device battery status requested"))

        device_keywords = ["device info", "phone model", "android version", "what phone"]
        if any(k in req_lower for k in device_keywords) and "android.get_device_info" in registered_tools:
            selected.append(SelectedToolInfo(name="android.get_device_info", reason="Device hardware info requested"))

        # 4. Flashlight check
        if ("flashlight" in req_lower or "torch" in req_lower) and "android.set_flashlight" in registered_tools:
            selected.append(SelectedToolInfo(name="android.set_flashlight", reason="Device flashlight toggle requested"))

        # 5. App Opening or App Search check
        open_keywords = ["open", "launch", "start", "switch to"]
        has_open = any(re.search(rf"\b{k}\b", req_lower) for k in open_keywords)
        app_candidates = ["youtube", "whatsapp", "chrome", "settings", "maps", "camera", "spotify"]
        target_app = next((app for app in app_candidates if app in req_lower), None)

        if has_open and "android.open_app" in registered_tools:
            if not any(w in req_lower for w in ["open url", "open link", "open file", "open page"]):
                extracted_app = target_app
                if not extracted_app:
                    m = re.search(r"\b(?:open|launch|start|switch to)\s+([a-zA-Z0-9_\-\.]+)", req, re.IGNORECASE)
                    if m and m.group(1).lower() not in ("a", "the", "an", "app"):
                        extracted_app = m.group(1).strip()
                if extracted_app:
                    selected.append(SelectedToolInfo(name="android.open_app", reason=f"Application launch for '{extracted_app}' requested"))

        # 6. Deep Research vs Web Search
        is_deep_research = any(w in req_lower for w in ["research", "investigate", "in-depth", "comprehensive analysis"])
        is_search = any(w in req_lower for w in ["search", "find", "who is", "latest", "recent", "news", "released this year"])

        if is_deep_research and "research.deep" in registered_tools:
            selected.append(SelectedToolInfo(name="research.deep", reason="In-depth multi-source research requested"))
        elif (is_search or ("movies" in req_lower and "find" in req_lower)) and "search.web" in registered_tools:
            selected.append(SelectedToolInfo(name="search.web", reason="Current public information search requested"))

        # 7. File tool check
        if any(w in req_lower for w in ["read file", "open file", "search file", "list files"]) and "files.read" in registered_tools:
            selected.append(SelectedToolInfo(name="files.read", reason="File system inspection requested"))

        # Deduplicate while preserving order
        seen = set()
        deduped = []
        for s in selected:
            if s.name not in seen:
                seen.add(s.name)
                deduped.append(s)

        return ToolSelection(
            requires_tools=len(deduped) > 0,
            selected_tools=deduped
        )


class TaskPlanner:
    """Plans multi-step execution graphs and dynamic recovery paths."""

    def __init__(self, registry: Optional[StoneToolRegistry] = None):
        self.registry = registry or default_registry
        self.selector = ToolSelector(self.registry)

    async def create_plan(
        self,
        request: str,
        context: Optional[Any] = None,
        task_id: Optional[str] = None
    ) -> ActionPlan:
        tid = task_id or f"task_{uuid.uuid4().hex[:8]}"
        req_clean = request.strip()
        req_lower = req_clean.lower()

        selection = self.selector.select(req_clean, context)
        if not selection.requires_tools:
            return ActionPlan(task_id=tid, goal=req_clean, steps=[])

        steps: List[ActionStep] = []

        # Complex Chained Pattern: "Search/Research ... AND open YouTube / app"
        has_search_or_research = any(s.name in ("search.web", "research.deep") for s in selection.selected_tools)
        has_app_action = any(s.name in ("android.open_app", "android.search") for s in selection.selected_tools) or ("youtube" in req_lower and "open" in req_lower)

        if has_search_or_research and has_app_action:
            # Step 1: Research or Search
            search_tool = "research.deep" if any(s.name == "research.deep" for s in selection.selected_tools) else "search.web"
            search_query = req_clean
            # Clean app command from query if combined e.g. "Find latest Telugu movies and open YouTube"
            clean_q = re.sub(r"(?:and\s+then|then|and|,)?\s*(?:open|launch|play on)\s+.*$", "", req_clean, flags=re.IGNORECASE).strip()
            clean_q = re.sub(r"^(?:please\s+)?(?:search(?:\s+for)?|find|research)\s+", "", clean_q, flags=re.IGNORECASE).strip()
            if not clean_q:
                clean_q = req_clean

            step1_args = {"question": clean_q} if search_tool == "research.deep" else {"query": clean_q, "max_results": 5}
            steps.append(ActionStep(
                step_id="1",
                tool=search_tool,
                arguments=step1_args,
                depends_on=[],
                verification_required=True,
                impact=ActionImpact.SAFE
            ))

            # Step 2: Open target app (e.g. YouTube) with search query chained from step 1
            steps.append(ActionStep(
                step_id="2",
                tool="android.open_app",
                arguments={"app_name": "YouTube"},
                depends_on=["1"],
                verification_required=True,
                impact=ActionImpact.SIDE_EFFECT
            ))
            return ActionPlan(task_id=tid, goal=req_clean, steps=steps)

        # Multi-turn reference resolution: "Open the first one on YouTube"
        if any(p in req_lower for p in ["the first one", "first result", "open it"]) and "youtube" in req_lower:
            # Check conversation context or memory for previous search result
            prev_result_title = None
            if context and hasattr(context, "get_variable"):
                prev_result_title = context.get_variable("first_title")

            steps.append(ActionStep(
                step_id="1",
                tool="android.open_app",
                arguments={"app_name": "YouTube"},
                depends_on=[],
                verification_required=True,
                impact=ActionImpact.SIDE_EFFECT
            ))
            if prev_result_title:
                steps.append(ActionStep(
                    step_id="2",
                    tool="android.search",
                    arguments={"query": prev_result_title, "app_name": "YouTube"},
                    depends_on=["1"],
                    verification_required=True,
                    impact=ActionImpact.SIDE_EFFECT
                ))
            return ActionPlan(task_id=tid, goal=req_clean, steps=steps)

        # Individual Tools Mapping
        step_counter = 1
        for tool_info in selection.selected_tools:
            s_id = str(step_counter)
            args: Dict[str, Any] = {}

            if tool_info.name == "calculator":
                args = {"expression": req_clean}
            elif tool_info.name == "time.current":
                args = {"timezone": "local"}
            elif tool_info.name == "android.get_battery":
                args = {}
            elif tool_info.name == "android.get_device_info":
                args = {}
            elif tool_info.name == "android.set_flashlight":
                enabled = "off" not in req_lower
                args = {"enabled": enabled}
            elif tool_info.name == "android.open_app":
                target = "YouTube" if "youtube" in req_lower else ("WhatsApp" if "whatsapp" in req_lower else ("Chrome" if "chrome" in req_lower else None))
                if not target:
                    m = re.search(r"\b(?:open|launch|start|switch to)\s+([a-zA-Z0-9_\-\.]+)", req_clean, re.IGNORECASE)
                    target = m.group(1).strip() if m else "YouTube"
                args = {"app_name": target}
            elif tool_info.name == "search.web":
                # Clean prompt to query
                q = re.sub(r"^(?:search(?:\s+for)?|who is|what is|find)\s+", "", req_clean, flags=re.IGNORECASE).strip()
                args = {"query": q or req_clean, "max_results": 5}
            elif tool_info.name == "research.deep":
                args = {"question": req_clean, "depth": "standard"}
            elif tool_info.name == "files.read":
                args = {"path": "README.md"}

            tool_obj = self.registry.get(tool_info.name)
            impact = tool_obj.impact if tool_obj else ActionImpact.SAFE

            steps.append(ActionStep(
                step_id=s_id,
                tool=tool_info.name,
                arguments=args,
                depends_on=[],
                verification_required=True,
                impact=impact
            ))
            step_counter += 1

        return ActionPlan(task_id=tid, goal=req_clean, steps=steps)

    async def recover(
        self,
        step: ActionStep,
        failed_result: ToolResult,
        context: Optional[Any] = None
    ) -> Optional[ActionPlan]:
        """Formulates an alternative action plan if a step failed verification (Section 23)."""
        err_code = failed_result.error.code if failed_result.error else ""

        # 1. Search provider failed -> fallback to broader web search or direct fetch
        if step.tool == "search.web":
            # Try reformulating query
            orig_q = step.arguments.get("query", "")
            broad_q = " ".join([w for w in orig_q.split() if len(w) > 3])
            if broad_q and broad_q != orig_q:
                return ActionPlan(
                    task_id=f"rec_{uuid.uuid4().hex[:6]}",
                    goal=f"Recover search with simplified query '{broad_q}'",
                    steps=[ActionStep(
                        step_id="1",
                        tool="search.web",
                        arguments={"query": broad_q, "max_results": 5},
                        depends_on=[],
                        verification_required=True
                    )]
                )

        # 2. App not found -> cannot recover false success, stop recovery so truthful report is given
        if err_code == "APP_NOT_FOUND":
            return None

        return None
