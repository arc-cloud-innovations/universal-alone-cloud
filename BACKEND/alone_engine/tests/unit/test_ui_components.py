"""Unit tests for ALONE Desktop UI components."""

import pytest
import tkinter as tk
from app.core.state import AssistantState
from ui.theme import Theme, STATE_COLORS
from ui.floating_orb import FloatingOrb
from ui.conversation import ConversationView
from ui.task_status import TaskStatusView
from ui.permissions import PermissionsView
from ui.health import HealthView
from ui.self_development import SelfDevelopmentView
from ui.settings import SettingsView
from ui.main_window import MainWindow
from app.core.assistant import Assistant
from app.database.database import Database
from app.voice.text_to_speech import MockTTS
from app.voice.speech_to_text import MockSTT
from app.wake.detector import MockWakeDetector


@pytest.fixture(scope="module")
def tk_root():
    """Headless/test Tk root window."""
    try:
        root = tk.Tk()
        root.withdraw()
        yield root
        root.destroy()
    except Exception as e:
        pytest.skip(f"Tkinter display not available: {e}")


def test_ui_theme_tokens():
    """Verifies that the theme system exposes expected color tokens and state mappings."""
    assert Theme.BG_MAIN == "#0D1117"
    assert Theme.CYAN == "#00E5FF"
    assert AssistantState.IDLE in STATE_COLORS
    assert AssistantState.LISTENING in STATE_COLORS
    assert AssistantState.THINKING in STATE_COLORS
    assert AssistantState.ERROR in STATE_COLORS


def test_floating_orb_states(tk_root):
    """Tests FloatingOrb initialization and dynamic state transitions."""
    orb = FloatingOrb(master=tk_root)
    assert orb.current_state == AssistantState.IDLE
    assert orb.is_expanded is False

    # State update to LISTENING should expand pill
    orb.set_state(AssistantState.LISTENING, "Listening...")
    assert orb.current_state == AssistantState.LISTENING
    assert orb.is_expanded is True
    assert "Listening" in orb.status_text

    # State update back to IDLE should collapse
    orb.set_state(AssistantState.IDLE)
    assert orb.current_state == AssistantState.IDLE
    assert orb.is_expanded is False
    orb.destroy()


def test_conversation_view(tk_root):
    """Tests ConversationView message rendering."""
    sent_cmds = []
    view = ConversationView(
        master=tk_root,
        on_send_command=lambda cmd: sent_cmds.append(cmd)
    )
    view.append_message(role="user", content="Hello ALONE")
    view.append_message(role="assistant", content="Hello! How can I help?", tool_used="chat")

    # Verify input submission
    view.input_entry.insert(0, "Test command")
    view._handle_submit()
    assert "Test command" in sent_cmds
    view.destroy()


def test_task_status_view(tk_root, tmp_path):
    """Tests TaskStatusView telemetry rendering."""
    assistant = Assistant(
        database=Database(str(tmp_path / "test_ui.db")),
        tts=MockTTS(),
        stt=MockSTT(),
        wake_detector=MockWakeDetector()
    )
    view = TaskStatusView(
        master=tk_root,
        get_system_context_fn=lambda: assistant.agent.get_system_context(),
        get_recent_tasks_fn=lambda: ["Opened Terminal", "Checked Health"]
    )
    view.refresh()
    assert view.card_cpu.lbl_val.cget("text") != ""
    assert view.card_ram.lbl_val.cget("text") != ""
    assert view.tasks_listbox.size() >= 2
    view.destroy()


def test_self_development_view(tk_root):
    """Tests SelfDevelopmentView stepper and execution flow."""
    view = SelfDevelopmentView(
        master=tk_root,
        on_inspect_code=lambda: "Code inspected",
        on_execute_update=lambda cmd: {"success": True, "report": "Update SUCCESS"},
        on_rollback=lambda: "Rollback OK"
    )

    # Test inspection click
    view._handle_inspect()
    assert "Code inspected" in view.report_text.get("1.0", tk.END)

    # Test update submission and progress
    view.update_entry.delete(0, tk.END)
    view.update_entry.insert(0, "ALONE, add a test command")
    view._handle_run_update()
    assert view.progress_bar["value"] == 100
    assert "Update SUCCESS" in view.report_text.get("1.0", tk.END)
    view.destroy()


def test_main_window_navigation(tk_root, tmp_path):
    """Tests MainWindow tab switching and orb integration."""
    assistant = Assistant(
        database=Database(str(tmp_path / "test_nav.db")),
        tts=MockTTS(),
        stt=MockSTT(),
        wake_detector=MockWakeDetector()
    )
    app = MainWindow(assistant=assistant)
    assert app.current_view_name == "conversation"

    # Switch to tasks view
    app.show_view("tasks")
    assert app.current_view_name == "tasks"

    # Switch to permissions view
    app.show_view("permissions")
    assert app.current_view_name == "permissions"

    # Switch to health view
    app.show_view("health")
    assert app.current_view_name == "health"

    # Switch to self_dev view
    app.show_view("self_dev")
    assert app.current_view_name == "self_dev"

    # Switch to settings view
    app.show_view("settings")
    assert app.current_view_name == "settings"

    app.destroy()
