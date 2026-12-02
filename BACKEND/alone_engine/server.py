"""
ALONE Assistant - Continuous Siri-Like System-Wide Voice Assistant Server
========================================================================
Connects directly to the 'alone' Flutter project, native macOS subsystem, and WebSocket IPC:
  - Local always-running Wake Engine ("Hey ALONE", "ALONE", "Hey Siri")
  - System-wide native global hotkey (Option + Space)
  - Seamless, non-activating floating cybernetic HUD overlay
  - Dynamic active context observation (Chrome, VS Code, Finder, Terminal, etc.)
  - Autonomous Universal UI Control Agent (OBSERVE -> PLAN -> ACTION -> VERIFY)
  - 15-State Assistant Machine & Event Bus with WebSocket broadcasting
  - Continuous multi-turn session tracking without wake-phrase repetition
  - 13-Subsystem Health Supervision and non-fatal auto-recovery
"""

import os
import re
import time
import json
import asyncio
import subprocess
import threading
from typing import Optional, List, Dict, Any
from fastapi import FastAPI, Request, WebSocket, WebSocketDisconnect
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel

from brain import brain, LLMBrain
from session_controller import session_controller, AssistantSystemState
from system_context import get_active_system_context, check_all_permissions
from floating_overlay import floating_overlay
from global_activator import global_activator
from ui_agent_bridge import ui_agent_bridge

# Core Subsystem Modules
from app.core.engine import alone_engine
from app.core.state_machine import AssistantState, global_state_machine
from app.core.event_bus import global_event_bus, SystemEvents
from app.health.health_monitor import health_monitor
from app.ipc.websocket_manager import ipc_manager
from app.wake.wake_engine import wake_engine
from app.voice.microphone import microphone_controller
from app.voice.tts import tts_service

app = FastAPI(title="ALONE Continuous System-Wide Voice Assistant", version="3.0.0")

# Enable Full CORS for Flutter Web, Desktop & Mobile clients
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

# Mount Cloud Mistral Brain & Universal OS API
from backend.api import router as cloud_api_router, ai_router
app.include_router(cloud_api_router)
app.include_router(ai_router)


# Mount Enterprise Auth & Zero-Trust Verification API
from app.api.v1.auth_router import router as auth_router
app.include_router(auth_router)

# Mount STONE 1.0 + CONTROL STONE 1.0 + ALONE Master Router APIs
import sys
alone_root = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
if alone_root not in sys.path:
    sys.path.insert(0, alone_root)

try:
    from brain.api.stone_api.routes import router as stone_api_router
    from brain.api.control_api.routes import router as control_api_router
    from brain.api.alone_routes import router as alone_master_api_router
    app.include_router(stone_api_router)
    app.include_router(control_api_router)
    app.include_router(alone_master_api_router)
except Exception as e:
    import logging
    logging.getLogger("server").warning(f"Could not load frontier brain routers: {e}")

try:
    from backend.stone.api.research_routes import router as stone_research_router
    app.include_router(stone_research_router)
    from backend.stone.api.tool_routes import router as stone_tool_router
    app.include_router(stone_tool_router)
    from backend.stone.api.memory_routes import router as stone_memory_router
    app.include_router(stone_memory_router)
    from backend.stone.api.vision_routes import router as stone_vision_router
    app.include_router(stone_vision_router)
    from backend.stone.api.agent_routes import router as stone_agent_router
    app.include_router(stone_agent_router)
    from backend.stone.api.prompt_routes import prompt_router as stone_prompt_router
    app.include_router(stone_prompt_router)
    from backend.stone.api.unified_routes import router as stone_unified_router
    app.include_router(stone_unified_router)
    from api.v1.neural_chain_routes import router as neural_chain_router
    app.include_router(neural_chain_router, prefix="/api/v1")
    app.include_router(neural_chain_router, prefix="/v1")
    app.include_router(neural_chain_router)
except Exception as e:
    import logging
    logging.getLogger("server").warning(f"Could not load stone routers: {e}")


class CommandRequest(BaseModel):
    command: str
    speak_audio: Optional[bool] = False


class ChatRequest(BaseModel):
    prompt: str
    system_prompt: Optional[str] = ""
    model: Optional[str] = None


class ActionRequest(BaseModel):
    action: str
    target: Optional[str] = ""


class WakeTriggerRequest(BaseModel):
    source: Optional[str] = "voice"
    phrase: Optional[str] = "Hey ALONE"
    command: Optional[str] = ""


class SettingsUpdate(BaseModel):
    wake_word_enabled: Optional[bool] = None
    hotkey_enabled: Optional[bool] = None
    floating_overlay_enabled: Optional[bool] = None
    timeout_seconds: Optional[int] = None


def play_chime():
    """Plays native macOS chime sound asynchronously without blocking."""
    def _play():
        try:
            chime = "/System/Library/Sounds/Tink.aiff"
            if os.path.exists(chime):
                subprocess.run(["afplay", chime], timeout=3, check=False)
        except Exception:
            pass
    threading.Thread(target=_play, daemon=True).start()


def speak_text(text: str):
    """Speaks text using native macOS TTS asynchronously."""
    tts_service.speak(text)


@app.on_event("startup")
async def startup_event():
    """Starts local wake engine, hotkey monitor, and pre-warms connection pool."""
    try:
        asyncio.create_task(brain.ask_async("ping", max_tokens=2))
    except Exception:
        pass

    # 1. Start Local Wake Engine in WAKE_READY state
    try:
        wake_engine.start()
    except Exception as e:
        print(f"[Server] Wake engine startup notice: {e}")

    # 2. Register Global Hotkey (Option + Space)
    try:
        global_activator.start_global_hotkey_listener()
        health_monitor.report_status("floating_ui", True, "Floating HUD & Global Hotkey active")
        print("[Server] Native macOS global hotkey listener active (Option + Space).")
    except Exception as e:
        print(f"[Server] Hotkey start notice: {e}")


@app.on_event("shutdown")
async def shutdown_event():
    """Cleanly releases connections and listeners."""
    wake_engine.stop()
    global_activator.stop_global_hotkey_listener()
    await brain.aclose()


# -----------------------------------------------------------------------------
# WebSocket Real-Time Event Stream (Zero Continuous Polling)
# -----------------------------------------------------------------------------

@app.websocket("/ws")
async def websocket_endpoint(websocket: WebSocket):
    """Real-time bidirectional event channel for Web UI and Flutter clients."""
    await ipc_manager.connect(websocket)
    try:
        # Send initial handshake state
        initial_payload = {
            "event": "CONNECTED",
            "state": global_state_machine.current_state.value,
            "session_active": session_controller.is_session_active(),
            "context": get_active_system_context()
        }
        await websocket.send_text(json.dumps(initial_payload))

        while True:
            raw_text = await websocket.receive_text()
            try:
                msg = json.loads(raw_text)
                action = msg.get("action")
                if action == "wake":
                    global_activator.trigger_activation(source="websocket")
                elif action == "sleep":
                    alone_engine.sleep()
                    session_controller.trigger_sleep()
                    floating_overlay.hide()
                elif action == "command":
                    cmd_text = msg.get("command", "")
                    if cmd_text:
                        # Process asynchronous command
                        asyncio.create_task(handle_command(CommandRequest(command=cmd_text, speak_audio=msg.get("speak_audio", False))))
            except Exception as parse_err:
                print(f"[WS] Message parse notice: {parse_err}")
    except WebSocketDisconnect:
        await ipc_manager.disconnect(websocket)
    except Exception:
        await ipc_manager.disconnect(websocket)


# -----------------------------------------------------------------------------
# System, Telemetry & Assistant Health Endpoints
# -----------------------------------------------------------------------------

@app.get("/")
def root():
    return {
        "name": "ALONE Continuous System-Wide Voice Assistant",
        "status": "Online",
        "version": "3.0.0",
        "connected": True,
        "platform": "macOS"
    }


@app.get("/health")
def health():
    report = health_monitor.get_full_health_report()
    return {
        "status": report["overall_status"].lower(),
        "platform": "macOS",
        "state": global_state_machine.current_state.value,
        "brain": "Stone 1.0 Foundation Online",
        "session_active": session_controller.is_session_active(),
        "subsystems": report["subsystems"]
    }


@app.get("/api/status")
def api_status():
    """Detailed status endpoint for frontend clients (Android / Flutter / Web)."""
    db_connected = False
    try:
        from app.database.database import Database
        from config.settings import get_settings
        db = Database(get_settings().alone_db_path)
        with db._get_connection() as conn:
            cur = conn.cursor()
            cur.execute("SELECT 1")
            db_connected = True
    except Exception:
        db_connected = False

    return {
        "status": "online",
        "service": "ALONE AI Backend",
        "version": "3.0.0",
        "database": "connected" if db_connected else "disconnected",
        "active_clients": len(ipc_manager.active_connections),
        "state": global_state_machine.current_state.value,
        "brain": "Stone 1.0 Foundation Online",
        "platform": "macOS"
    }


@app.get("/system")
def get_system():
    return brain.get_telemetry()


@app.get("/state")
def get_state():
    return {
        "state": global_state_machine.current_state.value,
        "session_active": session_controller.is_session_active(),
        "session_id": session_controller.current_session.session_id if session_controller.current_session else "none",
        "memory_turns": len(brain.history) // 2
    }


@app.get("/capabilities")
def get_capabilities():
    perms = check_all_permissions()
    return {
        "status": "ready",
        "platform": "macOS",
        "capabilities": [
            "llm_brain",
            "system_wide_activation",
            "wake_word_hey_alone",
            "global_hotkey_option_space",
            "floating_overlay_hud",
            "universal_ui_control",
            "task_decomposition",
            "visual_knowledge",
            "websocket_ipc",
            "voice"
        ],
        "permissions": perms
    }


@app.get("/permissions")
def get_permissions():
    """Returns macOS Accessibility and Microphone permission posture."""
    return check_all_permissions()


@app.get("/context/active")
def get_context():
    """Captures frontmost application, active window title, and active screen bounds."""
    return get_active_system_context()


@app.get("/front_window")
def get_front_window():
    ctx = get_active_system_context()
    return {"app": ctx.get("active_app", "Desktop"), "title": ctx.get("window_title", "")}


# -----------------------------------------------------------------------------
# System-Wide Activation & Session Management Endpoints
# -----------------------------------------------------------------------------

@app.post("/wake/trigger")
def wake_trigger(req: WakeTriggerRequest):
    """
    Triggers ALONE activation from voice, hotkey, or IPC:
    - Plays subtle audio chime
    - Captures active context
    - Displays floating overlay
    - Transitions state to WAKE_DETECTED -> SESSION_STARTED -> LISTENING
    """
    alone_engine.wake(matched_phrase=req.phrase or "Hey ALONE", source=req.source or "voice")
    res = global_activator.trigger_activation(
        source=req.source or "voice",
        matched_phrase=req.phrase or "Hey ALONE",
        command_payload=req.command or ""
    )
    return res


@app.get("/session/state")
def get_session_state():
    return {
        "state": global_state_machine.current_state.value,
        "session_active": session_controller.is_session_active(),
        "session": session_controller.current_session.to_dict() if session_controller.current_session else None,
        "context": get_active_system_context()
    }


@app.post("/session/sleep")
def session_sleep():
    """Transitions assistant into SLEEP state and returns to local wake detection."""
    alone_engine.sleep()
    session_controller.trigger_sleep()
    floating_overlay.hide()
    return {"status": "sleeping", "state": global_state_machine.current_state.value}


@app.post("/hud/show")
def hud_show(data: Optional[Dict[str, Any]] = None):
    ctx = get_active_system_context()
    app_name = (data or {}).get("app") or ctx.get("active_app", "Desktop")
    state = (data or {}).get("state") or "LISTENING"
    text = (data or {}).get("text") or f"Active on {app_name}"
    floating_overlay.show(active_app=app_name, state=state, text=text)
    return {"status": "showing", "app": app_name, "state": state}


@app.post("/hud/hide")
def hud_hide():
    floating_overlay.hide()
    return {"status": "hidden"}


@app.get("/settings")
def get_settings():
    return {
        "wake_word_enabled": global_activator.wake_enabled,
        "wake_phrase": "Hey ALONE",
        "global_hotkey": "Option + Space",
        "hotkey_enabled": global_activator.hotkey_enabled,
        "floating_overlay": True,
        "session_timeout_seconds": session_controller.timeout_seconds,
        "permissions": check_all_permissions()
    }


@app.post("/settings")
def update_settings(update: SettingsUpdate):
    if update.wake_word_enabled is not None:
        global_activator.wake_enabled = update.wake_word_enabled
    if update.hotkey_enabled is not None:
        global_activator.hotkey_enabled = update.hotkey_enabled
    if update.timeout_seconds is not None:
        session_controller.timeout_seconds = update.timeout_seconds
    return {"status": "updated", "settings": get_settings()}


# -----------------------------------------------------------------------------
# Direct LLM Brain Endpoints
# -----------------------------------------------------------------------------

@app.post("/brain/chat")
async def brain_chat(req: ChatRequest):
    """Direct conversational chat with memory."""
    response = await brain.chat(req.prompt)
    return {"prompt": req.prompt, "response": response}


@app.post("/brain/tasks")
async def brain_tasks(req: CommandRequest):
    """Direct task decomposition pipeline."""
    plan = await brain.decompose_tasks(req.command)
    return plan


@app.post("/brain/details")
async def brain_details(req: CommandRequest):
    """Direct visual knowledge dossier generation."""
    details = await brain.get_details(req.command)
    return details


@app.post("/brain/act")
def brain_act(req: ActionRequest):
    """Direct host OS action execution."""
    res = brain.execute_host_action(req.action, req.target or "")
    return {"status": "ok", "result": res}


@app.get("/brain/memory")
def get_brain_memory():
    """Inspects active conversation history."""
    return {"history": brain.history, "cached_queries": len(brain.cache)}


@app.delete("/brain/memory")
def clear_brain_memory():
    """Resets conversation history and cache."""
    brain.clear_memory()
    return {"status": "cleared"}


# -----------------------------------------------------------------------------
# Primary Unified Command Dispatcher (System-Wide & In-App)
# -----------------------------------------------------------------------------

@app.post("/command")
async def handle_command(req: CommandRequest):
    raw_cmd = req.command.strip()
    if not raw_cmd:
        return {"command": "", "response": "Ready for your command.", "state": "IDLE", "mode": "standby"}

    play_chime()

    # 1. Strip wake words (Hey ALONE, ALONE, Hey Siri, Siri, Ok Siri, Ok ALONE)
    clean_cmd = re.sub(
        r"^(hey\s+siri|siri|ok\s+siri|hey\s+alone|alone|ok\s+alone)[,\s:!\?]*",
        "",
        raw_cmd,
        flags=re.IGNORECASE
    ).strip()

    lower = clean_cmd.lower()

    # 2. Check Explicit Session Termination ("ALONE, go to sleep", "stop", "cancel")
    is_sleep_cmd = any(
        lower == p or lower.startswith(p + " ") or lower.endswith(" " + p)
        for p in ["go to sleep", "sleep", "stop", "cancel", "abort", "quiet", "bye", "goodnight", "dismiss"]
    )
    if is_sleep_cmd:
        alone_engine.sleep()
        session_controller.trigger_sleep()
        floating_overlay.set_state("IDLE", "Going to sleep.")
        time.sleep(0.3)
        floating_overlay.hide()
        msg = "Going to sleep. Wake me anytime by saying 'Hey ALONE' or pressing Option + Space."
        if req.speak_audio:
            speak_text(msg)
        return {
            "command": raw_cmd,
            "response": msg,
            "state": "IDLE",
            "mode": "sleep"
        }

    # 3. Capture Active Environment Context
    context = get_active_system_context()
    active_app = context.get("active_app", "Desktop")

    # 4. Activate or Touch Session Controller & State Machine
    if not session_controller.is_session_active():
        alone_engine.wake(matched_phrase="Hey ALONE", source="voice")
        session_controller.activate_wake(matched_phrase="Hey ALONE", source="voice", initial_context=context)

    session_controller.process_turn_start(clean_cmd or raw_cmd, active_app=active_app)
    global_event_bus.emit_sync(SystemEvents.TRANSCRIPT_FINAL, text=clean_cmd or raw_cmd)

    # 5. Show / Update Floating Overlay HUD & State Machine
    global_state_machine.transition_to(AssistantState.THINKING, detail=f"Processing: {clean_cmd}")
    global_event_bus.emit_sync(SystemEvents.THINKING, command=clean_cmd)

    floating_overlay.show(
        active_app=active_app,
        state="THINKING",
        text=clean_cmd or "Listening for your command..."
    )

    # If only wake phrase was spoken
    if not clean_cmd:
        msg = f"Yes, I'm listening on {active_app}."
        global_state_machine.transition_to(AssistantState.SPEAKING, detail=msg)
        floating_overlay.set_state("SPEAKING", msg)
        if req.speak_audio:
            speak_text(msg)
        session_controller.process_turn_complete(msg)
        global_state_machine.transition_to(AssistantState.LISTENING, detail="Waiting for command")
        return {"command": raw_cmd, "response": msg, "state": "LISTENING", "mode": "standby"}

    # -------------------------------------------------------------------------
    # Route 6: Universal UI Control Agent for Open-Screen Tasks
    # e.g., "Search for Flutter tutorials", "explain this error", "click download", "scroll down"
    # -------------------------------------------------------------------------
    is_ui_screen_task = (
        (context.get("is_browser") and any(verb in lower for verb in ["search", "find", "open", "click", "play", "scroll", "go to", "watch", "read"])) or
        (context.get("is_ide") and any(verb in lower for verb in ["explain", "fix", "error", "format", "run", "debug", "line", "code"])) or
        any(lower.startswith(prefix) for prefix in ["click ", "type ", "press ", "scroll ", "select ", "find ", "read window", "explain this"])
    )

    if is_ui_screen_task and not lower.startswith("get details") and not lower.startswith("tell me about"):
        global_state_machine.transition_to(AssistantState.WORKING, detail=f"Controlling {active_app}")
        global_event_bus.emit_sync(SystemEvents.ACTION_STARTED, action=clean_cmd, app=active_app)
        floating_overlay.set_state("OBSERVING", f"Observing {active_app} screen...")

        ui_res = ui_agent_bridge.execute_task(clean_cmd, context=context)
        resp = ui_res.get("message") or f"Action performed on {active_app}."
        mode = "universal_ui"

        global_event_bus.emit_sync(SystemEvents.ACTION_COMPLETED, result=ui_res)
        session_controller.process_turn_complete(resp)

        global_state_machine.transition_to(AssistantState.SPEAKING, detail=resp)
        floating_overlay.set_state("SPEAKING", resp)
        if req.speak_audio:
            speak_text(resp)

        global_state_machine.transition_to(AssistantState.WAITING, detail="Turn complete, session active")
        floating_overlay.set_state("COMPLETE", resp)

        return {
            "command": raw_cmd,
            "response": resp,
            "state": "COMPLETE",
            "mode": mode,
            "ui_result": ui_res,
            "context": context
        }

    # -------------------------------------------------------------------------
    # Route 7: Actionable Multi-Step Command Decomposition
    # -------------------------------------------------------------------------
    is_multi_task = (
        (" and " in lower and any(verb in lower for verb in ["open", "search", "launch", "check", "create", "click", "find"])) or
        (lower.startswith("open ") and ("search" in lower or "find" in lower)) or
        (lower.startswith("task") or "tasks" in lower)
    )

    if is_multi_task:
        global_state_machine.transition_to(AssistantState.PLANNING, detail="Decomposing task sequence")
        global_event_bus.emit_sync(SystemEvents.PLAN_CREATED, command=clean_cmd)
        floating_overlay.set_state("PLANNING", "Planning task sequence...")

        plan = await brain.decompose_tasks(clean_cmd)
        speech = plan.get("speech", f"Executing {len(plan.get('tasks', []))} tasks.")
        tasks = plan.get("tasks", [])

        global_state_machine.transition_to(AssistantState.WORKING, detail=f"Executing {len(tasks)} tasks")
        floating_overlay.set_state("WORKING", f"Executing {len(tasks)} tasks...")

        # Execute host actions on macOS
        for t in tasks:
            app_to_open = t.get("app")
            url_to_open = t.get("url")
            if app_to_open:
                brain.execute_host_action("open_app", app_to_open)
            if url_to_open:
                brain.execute_host_action("open_url", url_to_open)

        session_controller.process_turn_complete(speech)
        global_state_machine.transition_to(AssistantState.SPEAKING, detail=speech)
        floating_overlay.set_state("SPEAKING", speech)

        if req.speak_audio:
            speak_text(speech)

        global_state_machine.transition_to(AssistantState.WAITING, detail="Multi-task complete")
        floating_overlay.set_state("COMPLETE", speech)

        return {
            "command": raw_cmd,
            "response": speech,
            "state": "COMPLETE",
            "mode": "tasks",
            "tasks": tasks
        }

    # -------------------------------------------------------------------------
    # Route 8: System Hardware Telemetry, Time & Date
    # -------------------------------------------------------------------------
    if "ram" in lower or "memory" in lower:
        telemetry = brain.get_telemetry()
        resp = f"RAM utilization is at {telemetry['ram_percent']}%."
        mode = "hardware"
    elif "cpu" in lower or "processor" in lower:
        telemetry = brain.get_telemetry()
        resp = f"CPU workload is at {telemetry['cpu_percent']}%."
        mode = "hardware"
    elif "battery" in lower:
        telemetry = brain.get_telemetry()
        resp = f"Battery charge is at {telemetry['battery_percent']}%."
        mode = "hardware"
    elif "storage" in lower or "disk" in lower:
        telemetry = brain.get_telemetry()
        resp = f"Storage drive is {telemetry['disk_percent']}% full."
        mode = "hardware"
    elif "time" in lower:
        resp = f"Current time is {time.strftime('%I:%M %p')}."
        mode = "standby"
    elif "date" in lower or "day" in lower:
        resp = f"Today is {time.strftime('%A, %B %d, %Y')}."
        mode = "standby"

    # -------------------------------------------------------------------------
    # Route 9: Rich Details & Visual Knowledge Request
    # -------------------------------------------------------------------------
    elif (
        lower.startswith("get details") or
        lower.startswith("details on") or
        lower.startswith("details about") or
        lower.startswith("tell me about") or
        lower.startswith("what is ") or
        lower.startswith("who is ") or
        "ai agents" in lower or
        "quantum" in lower or
        "research" in lower
    ):
        global_state_machine.transition_to(AssistantState.THINKING, detail=f"Synthesizing details on {clean_cmd}")
        floating_overlay.set_state("THINKING", f"Synthesizing knowledge on {clean_cmd}...")

        details = await brain.get_details(clean_cmd)
        speech = details.get("speech", details.get("summary", f"Here are details on {details.get('topic')}."))

        session_controller.process_turn_complete(speech)
        global_state_machine.transition_to(AssistantState.SPEAKING, detail=speech)
        floating_overlay.set_state("SPEAKING", speech[:100] + "...")

        if req.speak_audio:
            speak_text(speech)

        global_state_machine.transition_to(AssistantState.WAITING, detail="Knowledge delivered")
        floating_overlay.set_state("COMPLETE", speech[:100] + "...")

        return {
            "command": raw_cmd,
            "response": speech,
            "state": "COMPLETE",
            "mode": "details",
            "details": details
        }

    # -------------------------------------------------------------------------
    # Route 10: Single Application Launch
    # -------------------------------------------------------------------------
    elif lower.startswith("open ") or lower.startswith("launch "):
        app_name = clean_cmd[5:].strip()
        brain.execute_host_action("open_app", app_name)
        resp = f"Opening {app_name}."
        mode = "tasks"
        tasks = [{
            "step": 1,
            "title": f"Task 1: Open {app_name}",
            "detail": f"Launched {app_name} application on macOS",
            "status": "completed",
            "app": app_name,
            "url": None
        }]

        session_controller.process_turn_complete(resp)
        global_state_machine.transition_to(AssistantState.SPEAKING, detail=resp)
        floating_overlay.set_state("SPEAKING", resp)

        if req.speak_audio:
            speak_text(resp)

        global_state_machine.transition_to(AssistantState.WAITING, detail="App launched")
        floating_overlay.set_state("COMPLETE", resp)

        return {
            "command": raw_cmd,
            "response": resp,
            "state": "COMPLETE",
            "mode": "tasks",
            "tasks": tasks
        }

    # -------------------------------------------------------------------------
    # Route 11: General Conversational Intelligence
    # -------------------------------------------------------------------------
    else:
        global_state_machine.transition_to(AssistantState.THINKING, detail="Conversational reasoning")
        floating_overlay.set_state("THINKING", "Thinking...")

        resp = await brain.chat(clean_cmd)
        mode = "standby"

    session_controller.process_turn_complete(resp)
    global_state_machine.transition_to(AssistantState.SPEAKING, detail=resp)
    floating_overlay.set_state("SPEAKING", resp[:90] + ("..." if len(resp) > 90 else ""))

    if req.speak_audio:
        speak_text(resp)

    global_state_machine.transition_to(AssistantState.WAITING, detail="Response delivered")
    floating_overlay.set_state("COMPLETE", resp[:90] + ("..." if len(resp) > 90 else ""))

    return {
        "command": raw_cmd,
        "response": resp,
        "state": "COMPLETE",
        "mode": mode
    }


if __name__ == "__main__":
    import uvicorn
    print("==========================================================")
    print("   ALONE Continuous Siri-Like Voice Assistant v3.0       ")
    print("   Native macOS Floating HUD + Global Hotkey Option+Space ")
    print("   WebSocket Event IPC: ws://127.0.0.1:8443/ws            ")
    print("   REST Endpoint:       http://127.0.0.1:8443             ")
    print("==========================================================")
    uvicorn.run(app, host="127.0.0.1", port=8443, log_level="info")
