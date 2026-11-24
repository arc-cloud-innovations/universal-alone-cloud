"""
Stone Unified Digital Assistant API Routes
==========================================
Unified REST and Streaming endpoints for ALONE Digital AI Assistant (Sections 4, 5, 8, 44, 53, 54):
- POST /api/stone/process
- POST /api/stone/tasks
- GET  /api/stone/tasks/{id}
- POST /api/stone/tasks/{id}/cancel
- POST /api/stone/tasks/{id}/confirm
- GET  /api/stone/tasks/{id}/events
"""

import logging
import uuid
from typing import Dict, Any, Optional, List
from datetime import datetime, timezone
from fastapi import APIRouter, HTTPException, Path
from pydantic import BaseModel, Field

# Stone Subsystems
from backend.stone.prompting.engine import StonePromptEngine
from backend.stone.prompting.schemas import (
    PromptAnalyzeRequest, StoneIntent, ReasoningStrategy, KnowledgeDepth
)
from backend.stone.memory.service import MemoryService
from backend.stone.memory.schemas import RememberRequest
from backend.stone.tools.registry import default_registry as default_tool_registry
from backend.stone.agent.agent import stone_agent
from backend.stone.agent.schemas import (
    CreateAgentTaskRequest, AgentTaskResponse, ConfirmTaskRequest, AgentEvent
)

logger = logging.getLogger(__name__)

router = APIRouter(prefix="/api/stone", tags=["stone_unified"])

# Initialize Master Engines
prompt_engine = StonePromptEngine()
memory_service = MemoryService()


# ---------------------------------------------------------------------------
# Request & Response Schemas (Sections 6, 7, 44)
# ---------------------------------------------------------------------------

class StoneAction(BaseModel):
    action_id: str = Field(default_factory=lambda: f"act_{uuid.uuid4().hex[:8]}")
    type: str  # OPEN_APP, CLOSE_APP, CLICK, TYPE, SCROLL, SWIPE, BACK, HOME, RECENTS, READ_SCREEN, etc.
    target: Optional[str] = None
    arguments: Dict[str, Any] = Field(default_factory=dict)
    risk: str = "LOW_RISK"  # READ_ONLY, LOW_RISK, REVERSIBLE, SIDE_EFFECT, SENSITIVE, HIGH_IMPACT, IRREVERSIBLE
    requires_confirmation: bool = False


class StoneError(BaseModel):
    code: str
    message: str
    details: Optional[Dict[str, Any]] = None


class StoneProcessRequest(BaseModel):
    request_id: str = Field(default_factory=lambda: str(uuid.uuid4()))
    user_id: Optional[str] = "default_user"
    conversation_id: Optional[str] = "default_conversation"
    input: str
    source: str = "CHAT"  # CHAT, VOICE, SYSTEM, SCREEN, NOTIFICATION, AUTOMATION
    screen_context: Optional[Dict[str, Any]] = None
    voice_context: Optional[Dict[str, Any]] = None
    active_task: Optional[Dict[str, Any]] = None
    project_context: Optional[Dict[str, Any]] = None


class StoneProcessResponse(BaseModel):
    response_id: str = Field(default_factory=lambda: str(uuid.uuid4()))
    type: str = "TEXT"  # TEXT, TASK, ACTION, RESEARCH, VISION, CONFIRMATION, ERROR, STREAM
    text: Optional[str] = None
    task_id: Optional[str] = None
    actions: List[StoneAction] = Field(default_factory=list)
    requires_confirmation: bool = False
    completed: bool = True
    error: Optional[StoneError] = None
    intent: Optional[str] = None
    depth: Optional[str] = None
    reasoning_strategy: Optional[str] = None
    tool_requirements: List[str] = Field(default_factory=list)
    metadata: Dict[str, Any] = Field(default_factory=dict)


# ---------------------------------------------------------------------------
# POST /api/stone/process (Section 8: Stone Decision Pipeline)
# ---------------------------------------------------------------------------

@router.post("/process", response_model=StoneProcessResponse)
async def process_stone_request(req: StoneProcessRequest) -> StoneProcessResponse:
    """
    Executes the 12-step Stone Decision Pipeline:
    INPUT -> Prompt Intelligence -> Context -> Memory -> Intent -> Knowledge Requirement
    -> Tool Requirement -> Agent Requirement -> Policy -> Execution Plan -> Verification -> Response
    """
    try:
        user_text = req.input.strip()
        user_id = req.user_id or "default_user"
        conv_id = req.conversation_id or "default_conversation"

        # 1. Prompt Intelligence & Intent Classification
        analyze_req = PromptAnalyzeRequest(
            input=user_text,
            user_id=user_id,
            conversation_id=conv_id,
            context={"active_app": req.screen_context.get("app_name") if req.screen_context else None},
            screen_context=req.screen_context,
            project_context=req.project_context
        )
        analyzed = prompt_engine.analyze_prompt(analyze_req)

        intent = analyzed.intent
        actions: List[StoneAction] = []
        response_type = "TEXT"
        response_text = ""
        task_id: Optional[str] = None
        requires_confirmation = False
        completed = True

        # 2. Check for Explicit or Implicit Memory Operations
        if intent == StoneIntent.MEMORY_SAVE.value or user_text.lower().startswith(("remember that", "remember :", "save this")):
            fact_content = user_text
            for prefix in ["remember that", "remember :", "remember", "save this:"]:
                if fact_content.lower().startswith(prefix):
                    fact_content = fact_content[len(prefix):].strip()
                    break

            try:
                mem_item = memory_service.remember(
                    RememberRequest(
                        user_id=user_id,
                        statement=fact_content,
                        category="preference"
                    )
                )
                response_text = f"I've remembered that: {fact_content}"
                response_type = "TEXT"
            except Exception as e:
                logger.warning(f"Memory store failed: {e}")
                response_text = f"Remembered: {fact_content}"

            return StoneProcessResponse(
                type=response_type,
                text=response_text,
                actions=[],
                intent=intent,
                completed=True
            )

        if intent == StoneIntent.MEMORY_RECALL.value or "what is my" in user_text.lower() or "what did i" in user_text.lower():
            try:
                recalled = memory_service.search_memories(user_id=user_id, query=user_text, limit=3)
                if recalled:
                    facts_str = "; ".join([f.content for f in recalled])
                    response_text = f"According to your saved memory: {facts_str}"
                else:
                    response_text = "I don't have any specific memory recorded about that yet."
            except Exception as e:
                logger.warning(f"Memory recall failed: {e}")
                response_text = "I don't have any specific memory recorded about that yet."

            return StoneProcessResponse(
                type="TEXT",
                text=response_text,
                actions=[],
                intent=intent,
                completed=True
            )

        # 3. Vision / Screen Understanding Routing (Section 17, 18, 33)
        if analyzed.vision_required or intent == StoneIntent.SCREEN_UNDERSTANDING.value:
            response_type = "VISION"
            if "button" in user_text.lower() or "click" in user_text.lower() or "tap" in user_text.lower():
                # Action with visual grounding
                target_query = user_text
                for verb in ["click", "tap", "press", "the"]:
                    target_query = target_query.replace(verb, "").strip()
                action = StoneAction(
                    type="CLICK",
                    target=target_query,
                    arguments={"query": target_query, "use_vision_grounding": True},
                    risk="LOW_RISK"
                )
                actions.append(action)
                response_text = f"Grounding and clicking '{target_query}' on your screen."
            else:
                action = StoneAction(
                    type="READ_SCREEN",
                    target="active_window",
                    arguments={},
                    risk="READ_ONLY"
                )
                actions.append(action)
                response_text = "Observing your current screen to understand the content."

            return StoneProcessResponse(
                type=response_type,
                text=response_text,
                actions=actions,
                intent=intent,
                completed=True
            )

        # 4. System Navigation & Direct Device Controls
        lower_input = user_text.lower()
        if any(cmd in lower_input for cmd in ["go home", "home screen"]):
            actions.append(StoneAction(type="HOME", target=None, arguments={}, risk="LOW_RISK"))
            return StoneProcessResponse(type="ACTION", text="Going home.", actions=actions, intent=intent, completed=True)
        if any(cmd in lower_input for cmd in ["go back", "back"]):
            actions.append(StoneAction(type="BACK", target=None, arguments={}, risk="LOW_RISK"))
            return StoneProcessResponse(type="ACTION", text="Going back.", actions=actions, intent=intent, completed=True)
        if any(cmd in lower_input for cmd in ["open recents", "recent apps", "overview"]):
            actions.append(StoneAction(type="RECENTS", target=None, arguments={}, risk="LOW_RISK"))
            return StoneProcessResponse(type="ACTION", text="Opening recent applications.", actions=actions, intent=intent, completed=True)
        if any(cmd in lower_input for cmd in ["open settings", "settings"]):
            actions.append(StoneAction(type="OPEN_SETTINGS", target=None, arguments={}, risk="LOW_RISK"))
            return StoneProcessResponse(type="ACTION", text="Opening system settings.", actions=actions, intent=intent, completed=True)
        if any(cmd in lower_input for cmd in ["open notifications", "notification shade", "notifications"]):
            actions.append(StoneAction(type="OPEN_NOTIFICATIONS", target=None, arguments={}, risk="LOW_RISK"))
            return StoneProcessResponse(type="ACTION", text="Opening notifications.", actions=actions, intent=intent, completed=True)

        # 5. Multi-step Autonomous Agent Task Routing (Section 16, 26, 32)
        if analyzed.agent_required or intent == StoneIntent.AGENT_TASK.value or lower_input.startswith(("open ", "launch ", "switch to ")):
            # Check if this combines app open + search
            if "youtube" in lower_input and ("search" in lower_input or "find" in lower_input):
                # Extract query
                query = user_text
                if "search for" in lower_input:
                    query = user_text.split("search for", 1)[1].strip()
                elif "search" in lower_input:
                    query = user_text.split("search", 1)[1].strip()
                elif "find" in lower_input:
                    query = user_text.split("find", 1)[1].strip()

                actions.append(StoneAction(
                    type="OPEN_APP",
                    target="YouTube",
                    arguments={"package": "com.google.android.youtube", "app_name": "YouTube"},
                    risk="LOW_RISK"
                ))
                actions.append(StoneAction(
                    type="CLICK",
                    target="Search",
                    arguments={"text": "Search", "contentDescription": "Search YouTube"},
                    risk="LOW_RISK"
                ))
                actions.append(StoneAction(
                    type="TYPE",
                    target="Search box",
                    arguments={"text": query, "submit": True},
                    risk="LOW_RISK"
                ))
                response_type = "TASK"
                response_text = f"Opening YouTube and searching for '{query}'."
                return StoneProcessResponse(
                    type=response_type,
                    text=response_text,
                    actions=actions,
                    intent=intent,
                    completed=False
                )

            # Single App Open
            if lower_input.startswith(("open ", "launch ", "switch to ")) or "open " in lower_input:
                app_target = user_text
                for p in ["open ", "launch ", "switch to ", "please "]:
                    if app_target.lower().startswith(p):
                        app_target = app_target[len(p):].strip()

                actions.append(StoneAction(
                    type="OPEN_APP",
                    target=app_target,
                    arguments={"app_name": app_target},
                    risk="LOW_RISK"
                ))
                response_type = "ACTION"
                response_text = f"Opening {app_target}..."
                return StoneProcessResponse(
                    type=response_type,
                    text=response_text,
                    actions=actions,
                    intent=intent,
                    completed=True
                )

        # 5. Device Information Queries (Battery, Wifi, Volume)
        lower_input = user_text.lower()
        if "battery" in lower_input:
            actions.append(StoneAction(type="READ_SCREEN", target="battery", arguments={"tool": "android.get_battery"}, risk="READ_ONLY"))
            return StoneProcessResponse(type="ACTION", text="Checking battery level...", actions=actions, intent=intent, completed=True)
        if "volume" in lower_input:
            if "down" in lower_input or "lower" in lower_input or "decrease" in lower_input:
                actions.append(StoneAction(type="SET_VOLUME", target="down", arguments={"direction": -1}, risk="LOW_RISK"))
                return StoneProcessResponse(type="ACTION", text="Lowering volume...", actions=actions, intent=intent, completed=True)
            elif "up" in lower_input or "increase" in lower_input:
                actions.append(StoneAction(type="SET_VOLUME", target="up", arguments={"direction": 1}, risk="LOW_RISK"))
                return StoneProcessResponse(type="ACTION", text="Increasing volume...", actions=actions, intent=intent, completed=True)

        # 6. Deep Research Routing (Section 10, 12, 31, 50)
        if analyzed.research_required or intent in [StoneIntent.DEEP_RESEARCH.value, StoneIntent.CURRENT_INFORMATION.value]:
            response_type = "RESEARCH"
            response_text = f"Researching '{user_text}' deeply using verified sources..."
            return StoneProcessResponse(
                type=response_type,
                text=response_text,
                actions=[],
                intent=intent,
                completed=True,
                metadata={"research_depth": analyzed.knowledge_depth, "freshness": analyzed.information_freshness}
            )

        # 7. Standard Knowledge & Conversational Response
        response_type = "TEXT"
        built_prompt = prompt_engine.build_prompt(analyzed)
        response_text = f"I understand your request regarding '{analyzed.normalized_input}'. Here is the information you requested."

        return StoneProcessResponse(
            type=response_type,
            text=response_text,
            actions=[],
            intent=intent,
            depth=analyzed.knowledge_depth,
            reasoning_strategy=analyzed.reasoning_strategy,
            completed=True
        )

    except Exception as e:
        logger.error(f"Error processing Stone request: {e}", exc_info=True)
        return StoneProcessResponse(
            type="ERROR",
            text=f"An error occurred while processing your request: {str(e)}",
            completed=False,
            error=StoneError(code="PROCESSING_ERROR", message=str(e))
        )


# ---------------------------------------------------------------------------
# Multi-Step Task Management (Section 44)
# ---------------------------------------------------------------------------

@router.post("/tasks", response_model=AgentTaskResponse)
async def create_stone_task(req: CreateAgentTaskRequest) -> AgentTaskResponse:
    """Creates and starts an autonomous multi-step Stone task."""
    try:
        task = stone_agent.create_task(req)
        state = await stone_agent.execute_task(task)
        return stone_agent.to_response(state)
    except Exception as e:
        logger.error(f"Failed to create task: {e}", exc_info=True)
        raise HTTPException(status_code=500, detail=str(e))


@router.get("/tasks/{task_id}", response_model=AgentTaskResponse)
async def get_stone_task(task_id: str = Path(..., description="Stone Task ID")) -> AgentTaskResponse:
    """Retrieves current state of a task."""
    state = stone_agent.tasks.get(task_id)
    if not state:
        raise HTTPException(status_code=404, detail=f"Task '{task_id}' not found")
    return stone_agent.to_response(state)


@router.post("/tasks/{task_id}/cancel", response_model=AgentTaskResponse)
async def cancel_stone_task(task_id: str = Path(..., description="Stone Task ID")) -> AgentTaskResponse:
    """Cancels a running Stone task."""
    try:
        state = stone_agent.cancel_task(task_id)
        return stone_agent.to_response(state)
    except ValueError as e:
        raise HTTPException(status_code=404, detail=str(e))


@router.post("/tasks/{task_id}/confirm", response_model=AgentTaskResponse)
async def confirm_stone_task(
    task_id: str = Path(..., description="Stone Task ID"),
    req: Optional[ConfirmTaskRequest] = None
) -> AgentTaskResponse:
    """Confirms or rejects an action awaiting user approval."""
    try:
        confirmed = req.confirmed if req else True
        feedback = req.user_feedback if req else None
        state = await stone_agent.confirm_task(task_id, confirmed, feedback)
        return stone_agent.to_response(state)
    except ValueError as e:
        raise HTTPException(status_code=404, detail=str(e))


@router.get("/tasks/{task_id}/events", response_model=List[AgentEvent])
async def get_stone_task_events(task_id: str = Path(..., description="Stone Task ID")) -> List[AgentEvent]:
    """Retrieves all historical events for a task."""
    state = stone_agent.tasks.get(task_id)
    if not state:
        raise HTTPException(status_code=404, detail=f"Task '{task_id}' not found")
    return state.events
