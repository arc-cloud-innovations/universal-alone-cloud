"""
Stone 5.0 - Agent Dynamic Planner
=================================
Generates and adapts multi-step execution plans based on goal, memory, and live observations (Sections 9, 10, 28).
"""

from typing import List, Dict, Any, Optional
import uuid

from backend.stone.agent.schemas import AgentStep, ActionRisk
from backend.stone.agent.objectives import AgentObjective
from backend.stone.agent.state import AgentState


class AgentPlanner:
    """Plans multi-step capability sequences."""

    @classmethod
    def create_initial_plan(cls, objective: AgentObjective, live_context: Optional[Dict[str, Any]] = None) -> List[AgentStep]:
        """Creates initial step plan adapted to current device state (Section 28)."""
        steps: List[AgentStep] = []
        p_lower = objective.goal.lower()

        # Check if YouTube is already in foreground (Section 28 Adaptive planning)
        current_app = (live_context.get("foreground_app") if live_context else None) or ""
        youtube_already_open = "youtube" in current_app.lower()

        # Case 1: YouTube Search & Play Flow
        if "youtube" in p_lower:
            step1_id = f"step_{uuid.uuid4().hex[:6]}"
            step2_id = f"step_{uuid.uuid4().hex[:6]}"
            step3_id = f"step_{uuid.uuid4().hex[:6]}"

            if not youtube_already_open:
                steps.append(AgentStep(
                    id=step1_id,
                    description="Open YouTube application",
                    action="android.open_app",
                    arguments={"app_name": "YouTube"},
                    expected_observation="YouTube foreground package verified",
                    risk_level=ActionRisk.LOW_RISK.value
                ))
                parent_id = step1_id
            else:
                parent_id = None

            if "search" in p_lower:
                query = p_lower.split("search for")[-1].split("search")[-1].strip()
                query = query.rstrip(".").strip() or "trending"
                steps.append(AgentStep(
                    id=step2_id,
                    description=f"Search for '{query}' on YouTube",
                    action="android.search",
                    arguments={"app_name": "YouTube", "query": query},
                    depends_on=[parent_id] if parent_id else [],
                    expected_observation="Search results displayed",
                    risk_level=ActionRisk.LOW_RISK.value
                ))
                parent_id = step2_id

            if any(kw in p_lower for kw in ["first", "play", "open the first"]):
                steps.append(AgentStep(
                    id=step3_id,
                    description="Open the first video result",
                    action="vision.ground",
                    arguments={"query": "open the first result", "action_type": "click"},
                    depends_on=[parent_id] if parent_id else [],
                    expected_observation="Video playback started",
                    risk_level=ActionRisk.LOW_RISK.value
                ))

            if not steps:
                steps.append(AgentStep(
                    id=step1_id,
                    description="Open YouTube application",
                    action="android.open_app",
                    arguments={"app_name": "YouTube"},
                    expected_observation="YouTube foreground package verified",
                    risk_level=ActionRisk.LOW_RISK.value
                ))
            return steps

        # Case 2: Destructive / High Impact Actions (Section 20 & 21)
        if any(kw in p_lower for kw in ["delete", "remove", "erase", "format", "wipe"]):
            steps.append(AgentStep(
                id=f"step_{uuid.uuid4().hex[:6]}",
                description=f"Perform deletion for {objective.goal}",
                action="android.open_app",
                arguments={"action": "delete", "target": objective.goal},
                expected_observation="Deletion operation completed",
                risk_level=ActionRisk.HIGH_IMPACT.value
            ))
            return steps

        # Case 3: Math / Calculator
        if any(char in p_lower for char in ["+", "-", "*", "/", "%"]) or "calculate" in p_lower:
            calc_expr = p_lower.replace("calculate", "").replace("what is", "").replace("evaluate", "").replace("?", "").strip()
            steps.append(AgentStep(
                id=f"step_{uuid.uuid4().hex[:6]}",
                description="Evaluate mathematical expression",
                action="calculator",
                arguments={"expression": calc_expr},
                expected_observation="Calculation result",
                risk_level=ActionRisk.READ_ONLY.value
            ))
            return steps

        # Case 4: Deep Research
        if "research" in p_lower:
            topic = p_lower.replace("research", "").strip()
            clean_topic = topic.split(" and open")[0].split(" then open")[0].rstrip(".").strip() or topic
            step_r_id = f"step_{uuid.uuid4().hex[:6]}"
            steps.append(AgentStep(
                id=step_r_id,
                description=f"Conduct research on {clean_topic}",
                action="deep_research",
                arguments={"question": clean_topic, "query": clean_topic},
                expected_observation="Research findings synthesized with citations",
                risk_level=ActionRisk.READ_ONLY.value
            ))
            if "open" in p_lower or "website" in p_lower:
                step_o_id = f"step_{uuid.uuid4().hex[:6]}"
                steps.append(AgentStep(
                    id=step_o_id,
                    description="Open relevant website or browser",
                    action="android.open_app",
                    arguments={"app_name": "Chrome"},
                    depends_on=[step_r_id],
                    expected_observation="Browser opened to research findings",
                    risk_level=ActionRisk.LOW_RISK.value
                ))
            return steps

        # Case 4: General App Opening
        if "open" in p_lower:
            target_app = p_lower.replace("open", "").strip()
            steps.append(AgentStep(
                id=f"step_{uuid.uuid4().hex[:6]}",
                description=f"Open {target_app} application",
                action="android.open_app",
                arguments={"app_name": target_app},
                expected_observation=f"{target_app} in foreground",
                risk_level=ActionRisk.LOW_RISK.value
            ))
            return steps

        # Case 5: Screen Inspection
        if any(kw in p_lower for kw in ["screen", "look", "see", "read"]):
            steps.append(AgentStep(
                id=f"step_{uuid.uuid4().hex[:6]}",
                description="Inspect and summarize active screen",
                action="android.inspect_screen",
                arguments={"question": objective.goal},
                expected_observation="Visual screen summary",
                risk_level=ActionRisk.READ_ONLY.value
            ))
            return steps

        # Default: Web search / tool answer
        steps.append(AgentStep(
            id=f"step_{uuid.uuid4().hex[:6]}",
            description=f"Find answer for '{objective.goal}'",
            action="search.web",
            arguments={"query": objective.goal},
            expected_observation="Search answer",
            risk_level=ActionRisk.READ_ONLY.value
        ))
        return steps
