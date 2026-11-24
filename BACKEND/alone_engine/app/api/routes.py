import os
import sys
import time
import subprocess
from typing import Dict, Any, Optional
from fastapi import APIRouter, HTTPException
from app.core.assistant import Assistant
from app.api.schemas import (
    HealthResponse, StateResponse, CommandRequest, CommandResponse,
    SessionStartResponse, SessionStopResponse
)

router = APIRouter()
_assistant_instance: Optional[Assistant] = None
_hud_process: Optional[subprocess.Popen] = None
_latest_voice_event: Dict[str, Any] = {
    "is_listening": True,
    "is_speaking": False,
    "last_transcript": "",
    "last_response": "",
    "frontmost_app": "Finder",
    "timestamp": time.time()
}


def set_assistant(assistant: Assistant) -> None:
    global _assistant_instance
    _assistant_instance = assistant


def get_assistant() -> Assistant:
    global _assistant_instance
    if not _assistant_instance:
        raise HTTPException(status_code=500, detail="ALONE Assistant core is not initialized.")
    return _assistant_instance


@router.get("/health", response_model=HealthResponse)
def health_check():
    assistant = get_assistant()
    return HealthResponse(
        status="healthy",
        platform=assistant.agent.platform_name,
        state=assistant.state_machine.current_state.value,
        ai_provider=assistant.ai_provider.provider_name,
        ai_model=getattr(assistant.ai_provider, "model", None)
    )


@router.get("/system")
def get_system():
    assistant = get_assistant()
    return assistant.agent.get_system_context().model_dump()


@router.get("/capabilities")
def get_capabilities():
    assistant = get_assistant()
    return {
        "capabilities": assistant.agent.get_capabilities(),
        "permissions": {k: v.value for k, v in assistant.agent.get_permissions().items()}
    }


@router.get("/state", response_model=StateResponse)
def get_state():
    assistant = get_assistant()
    session = assistant.session_manager.get_current_session()
    return StateResponse(
        state=assistant.state_machine.current_state.value,
        session_active=assistant.session_manager.is_session_active(),
        session_id=session.session_id if session else None
    )


@router.post("/command", response_model=CommandResponse)
def execute_command(req: CommandRequest):
    assistant = get_assistant()
    # If speak_audio is explicitly requested (e.g. from native floating HUD), let system TTS speak.
    speak = bool(req.speak_audio)
    response_text = assistant.handle_user_input(req.command, speak_audio=speak)
    
    # Update global voice event tracking for HUDs
    _latest_voice_event["last_transcript"] = req.command
    _latest_voice_event["last_response"] = response_text
    _latest_voice_event["timestamp"] = time.time()
    
    return CommandResponse(
        command=req.command,
        response=response_text,
        state=assistant.state_machine.current_state.value
    )


@router.post("/session/start", response_model=SessionStartResponse)
def start_session():
    assistant = get_assistant()
    sess = assistant.session_manager.start_session()
    return SessionStartResponse(session_id=sess.session_id)


@router.post("/session/stop", response_model=SessionStopResponse)
def stop_session():
    assistant = get_assistant()
    assistant.session_manager.end_session(reason="api_request")
    return SessionStopResponse()


@router.get("/front_window")
def get_front_window():
    try:
        from app.agents.macos.applications import MacOSApplicationController
        app = MacOSApplicationController.get_frontmost_app()
    except Exception:
        app = "Finder"
    _latest_voice_event["frontmost_app"] = app
    return {"frontmost_app": app}


@router.get("/voice/status")
def get_voice_status():
    try:
        from app.agents.macos.applications import MacOSApplicationController
        _latest_voice_event["frontmost_app"] = MacOSApplicationController.get_frontmost_app()
    except Exception:
        pass
    return _latest_voice_event


@router.post("/voice/status")
def update_voice_status(data: Dict[str, Any]):
    if "transcript" in data:
        _latest_voice_event["last_transcript"] = data["transcript"]
    if "is_listening" in data:
        _latest_voice_event["is_listening"] = bool(data["is_listening"])
    if "is_speaking" in data:
        _latest_voice_event["is_speaking"] = bool(data["is_speaking"])
    if "response" in data:
        _latest_voice_event["last_response"] = data["response"]
    _latest_voice_event["timestamp"] = time.time()
    return {"status": "ok", "state": _latest_voice_event}


@router.post("/hud/launch")
def launch_floating_hud():
    global _hud_process
    if _hud_process is not None and _hud_process.poll() is None:
        return {"status": "already_running", "pid": _hud_process.pid}
    
    script_path = os.path.join(os.path.dirname(os.path.dirname(__file__)), "system", "floating_hud.py")
    python_bin = sys.executable
    _hud_process = subprocess.Popen([python_bin, script_path], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    return {"status": "launched", "pid": _hud_process.pid}


@router.post("/hud/close")
def close_floating_hud():
    global _hud_process
    if _hud_process is not None and _hud_process.poll() is None:
        _hud_process.terminate()
        _hud_process = None
        return {"status": "closed"}
    return {"status": "not_running"}


@router.get("/hud/status")
def get_hud_status():
    global _hud_process
    is_running = (_hud_process is not None and _hud_process.poll() is None)
    return {"is_running": is_running, "pid": _hud_process.pid if is_running else None}


@router.get("/device/status")
def get_device_status():
    from app.agents.macos.device_control import MacOSDeviceController
    return MacOSDeviceController.get_device_overview()


@router.post("/device/control")
def control_device(data: Dict[str, Any]):
    from app.agents.macos.device_control import MacOSDeviceController
    feature = data.get("feature", "").lower().strip()
    action = data.get("action", "").lower().strip()
    level = data.get("level") if data.get("level") is not None else data.get("value")

    if feature in ["wifi", "wi-fi"]:
        return MacOSDeviceController.wifi_control(action=action)
    elif feature in ["bluetooth", "bt"]:
        return MacOSDeviceController.bluetooth_control(action=action)
    elif feature in ["volume", "audio", "sound"]:
        return MacOSDeviceController.volume_control(action=action, level=level)
    elif feature in ["brightness", "display"]:
        return MacOSDeviceController.brightness_control(action=action, level=level)
    elif feature in ["dark_mode", "appearance", "theme"]:
        return MacOSDeviceController.dark_mode_control(action=action)
    elif feature in ["power", "system"]:
        return MacOSDeviceController.power_control(action=action)
    else:
        raise HTTPException(status_code=400, detail=f"Unknown device feature '{feature}'. Supported: wifi, bluetooth, volume, brightness, dark_mode, power.")


@router.get("/screen/frames")
def get_screen_frames(app_name: Optional[str] = None):
    """Scans and returns the current marked frames on the active window screen."""
    from app.ui_control.marked_frames import MarkedFrameEngine
    frames = MarkedFrameEngine.capture_and_mark_screen(app_name=app_name)
    return {
        "success": True,
        "count": len(frames),
        "frames": [f.model_dump() for f in frames],
        "annotated_image": "/tmp/alone_marked_frames.png"
    }


@router.post("/screen/click_frame")
def click_screen_frame(data: Dict[str, Any]):
    """Clicks or opens a marked frame by target name (typo-tolerant) or frame index."""
    from app.ui_control.marked_frames import MarkedFrameEngine
    target = data.get("target", "")
    action = data.get("action", "click")
    app_name = data.get("app_name")
    if not target:
        raise HTTPException(status_code=400, detail="Target name or frame index is required.")
    return MarkedFrameEngine.click_or_open_frame(
        target_query=target,
        user_command=action + " " + target,
        app_name=app_name
    )


@router.post("/notes/create")
def create_note_endpoint(data: Dict[str, Any]):
    """Creates a new note with rich formatting, title, and optional checklist."""
    from app.agents.macos.notes import MacOSNotesController
    title = data.get("title", "New Note")
    content = data.get("content", "")
    checklist = data.get("checklist")
    folder = data.get("folder", "Notes")
    return MacOSNotesController.create_note(title=title, content=content, checklist=checklist, folder=folder)


@router.get("/notes/tools")
def get_notes_tools_endpoint():
    """Discovers Notes window screen tools and lists natural voice commands."""
    from app.agents.macos.notes import MacOSNotesController
    return MacOSNotesController.discover_notes_screen_tools()


@router.post("/notes/hud")
def launch_notes_hud_endpoint():
    """Launches the dual-frame Red Voice Dock and Green Tools Panel HUD."""
    import subprocess, sys, os
    hud_path = os.path.join(os.path.dirname(os.path.dirname(__file__)), "system", "notes_hud.py")
    subprocess.Popen([sys.executable, hud_path])
    return {"success": True, "message": "Launched ALONE Notes Dual-Frame HUD (Red Voice Wave + Green Tools Panel)."}



