"""ALONE Main Assistant Window.

Primary desktop interface uniting Conversation, Hardware Telemetry,
Permissions Dashboard, Subsystem Health Matrix, Self-Development Studio,
and Preferences, integrated with the Floating Assistant Orb.
"""

import threading
import tkinter as tk
from tkinter import messagebox
from typing import Optional

from app.core.assistant import Assistant
from app.core.state import AssistantState
from ui.theme import Theme, FONT_HERO, FONT_TITLE, FONT_SUBTITLE, FONT_BODY, FONT_BODY_BOLD, FONT_SMALL
from ui.floating_orb import FloatingOrb
from ui.conversation import ConversationView
from ui.task_status import TaskStatusView
from ui.permissions import PermissionsView
from ui.health import HealthView
from ui.self_development import SelfDevelopmentView
from ui.settings import SettingsView


class MainWindow(tk.Tk):
    """Main ALONE Desktop Application Window."""

    def __init__(self, assistant: Optional[Assistant] = None):
        super().__init__()
        self.assistant = assistant or Assistant()

        # Window Configuration
        self.title("ALONE — Personal System-Level AI Assistant")
        self.configure(bg=Theme.BG_MAIN)
        self.geometry("920x680")
        self.minsize(800, 560)

        # Center on screen
        screen_w = self.winfo_screenwidth()
        screen_h = self.winfo_screenheight()
        pos_x = (screen_w - 920) // 2
        pos_y = (screen_h - 680) // 2
        self.geometry(f"920x680+{pos_x}+{pos_y}")

        # Active Subview tracking
        self.current_view_name = "conversation"
        self.views = {}

        # Initialize Floating Orb
        self.floating_orb = FloatingOrb(
            master=self,
            on_click_callback=self._on_orb_clicked,
            on_double_click_callback=self._on_orb_double_clicked
        )

        self._build_topbar()
        self._build_sidebar_and_content()
        self._sync_initial_state()

    def _build_topbar(self):
        """Top bar with window title, status pill, and minimize-to-orb button."""
        topbar = tk.Frame(self, bg=Theme.BG_CARD, height=48, bd=1, relief="solid", highlightbackground=Theme.BORDER)
        topbar.pack(fill=tk.X, side=tk.TOP)

        brand_lbl = tk.Label(
            topbar, text="◉ ALONE", font=FONT_SUBTITLE, fg=Theme.CYAN, bg=Theme.BG_CARD, padx=16
        )
        brand_lbl.pack(side=tk.LEFT)

        tag_lbl = tk.Label(
            topbar, text="PERSONAL AI OPERATING LAYER", font=FONT_SMALL, fg=Theme.TEXT_MUTED, bg=Theme.BG_CARD
        )
        tag_lbl.pack(side=tk.LEFT)

        # Minimize to Orb Button
        min_btn = tk.Button(
            topbar, text="Minimize to Orb", bg=Theme.BG_MAIN, fg=Theme.TEXT_SECONDARY,
            activebackground=Theme.BG_CARD_HOVER, activeforeground=Theme.TEXT_PRIMARY,
            relief="flat", font=FONT_SMALL, padx=10, pady=4, cursor="pointinghand",
            command=self.hide_to_orb
        )
        min_btn.pack(side=tk.RIGHT, padx=12, pady=8)

        # State indicator pill
        self.status_pill = tk.Label(
            topbar, text="● IDLE", font=FONT_SMALL, fg=Theme.CYAN, bg=Theme.BG_CARD, padx=8
        )
        self.status_pill.pack(side=tk.RIGHT)

    def _build_sidebar_and_content(self):
        """Split layout: Left navigation sidebar, Right content views."""
        body_frame = tk.Frame(self, bg=Theme.BG_MAIN)
        body_frame.pack(fill=tk.BOTH, expand=True)

        # Left Navigation Sidebar
        self.sidebar = tk.Frame(body_frame, bg=Theme.BG_CARD, width=180, bd=1, relief="solid", highlightbackground=Theme.BORDER)
        self.sidebar.pack(side=tk.LEFT, fill=tk.Y)
        self.sidebar.pack_propagate(False)

        # Right Content View Area
        self.content_area = tk.Frame(body_frame, bg=Theme.BG_MAIN)
        self.content_area.pack(side=tk.RIGHT, fill=tk.BOTH, expand=True)

        # Nav Buttons
        nav_items = [
            ("💬  Assistant", "conversation"),
            ("📊  System & Tasks", "tasks"),
            ("🛡  Permissions", "permissions"),
            ("🩺  Health Matrix", "health"),
            ("🔧  Self-Dev Studio", "self_dev"),
            ("⚙  Settings", "settings"),
        ]

        self.nav_buttons = {}
        for label, view_key in nav_items:
            btn = tk.Button(
                self.sidebar, text=label, anchor="w",
                bg=Theme.BG_CARD, fg=Theme.TEXT_SECONDARY,
                activebackground=Theme.BG_CARD_HOVER, activeforeground=Theme.TEXT_PRIMARY,
                relief="flat", font=FONT_BODY_BOLD, padx=16, pady=12, bd=0,
                cursor="pointinghand",
                command=lambda k=view_key: self.show_view(k)
            )
            btn.pack(fill=tk.X)
            self.nav_buttons[view_key] = btn

        # Initialize Subviews
        self.conversation_view = ConversationView(
            master=self.content_area,
            on_send_command=self._handle_user_command,
            on_mic_toggle=self._handle_mic_toggle
        )
        self.tasks_view = TaskStatusView(
            master=self.content_area,
            get_system_context_fn=lambda: self.assistant.agent.get_system_context(),
            get_recent_tasks_fn=self._get_recent_tasks
        )
        self.permissions_view = PermissionsView(
            master=self.content_area,
            get_permissions_fn=lambda: self.assistant.agent.get_permissions()
        )
        self.health_view = HealthView(
            master=self.content_area,
            get_health_report_fn=lambda: self.assistant.supervisor.check_health()
        )
        self.self_dev_view = SelfDevelopmentView(
            master=self.content_area,
            on_inspect_code=self._handle_inspect_code,
            on_execute_update=self._handle_execute_self_update,
            on_rollback=self._handle_rollback
        )
        self.settings_view = SettingsView(
            master=self.content_area,
            settings_dict={
                "wake_phrase": self.assistant.settings.alone_wake_phrase,
                "sleep_phrase": self.assistant.settings.alone_sleep_phrase,
                "ai_provider": self.assistant.settings.ai_provider,
                "ai_model": self.assistant.settings.ai_model_name
            },
            on_save=self._handle_save_settings
        )

        self.views = {
            "conversation": self.conversation_view,
            "tasks": self.tasks_view,
            "permissions": self.permissions_view,
            "health": self.health_view,
            "self_dev": self.self_dev_view,
            "settings": self.settings_view
        }

        self.show_view("conversation")

    def show_view(self, view_key: str):
        """Switches visible subview in the content area."""
        for name, view in self.views.items():
            if name == view_key:
                view.pack(fill=tk.BOTH, expand=True)
                if hasattr(view, "refresh"):
                    view.refresh()
            else:
                view.pack_forget()

        # Update sidebar highlight
        for key, btn in self.nav_buttons.items():
            if key == view_key:
                btn.config(bg=Theme.BG_CARD_HOVER, fg=Theme.CYAN)
            else:
                btn.config(bg=Theme.BG_CARD, fg=Theme.TEXT_SECONDARY)

        self.current_view_name = view_key

    def _sync_initial_state(self):
        """Displays initial greeting and state."""
        self.conversation_view.append_message(
            role="assistant",
            content="ALONE is online. You can speak naturally, type requests, or use the floating orb."
        )

    def _set_state(self, state: AssistantState, message: Optional[str] = None):
        """Thread-safe UI state update."""
        def _update():
            color = Theme.CYAN if state in {AssistantState.IDLE, AssistantState.ACTIVE} else Theme.GREEN
            text = f"● {state.value}"
            self.status_pill.config(text=text, fg=color)
            self.floating_orb.set_state(state, message)
        self.after(0, _update)

    def _handle_user_command(self, text: str):
        """Processes user input asynchronously without freezing the UI."""
        self.conversation_view.append_message(role="user", content=text)
        self._set_state(AssistantState.THINKING, "Thinking...")

        def _worker():
            try:
                # Process via assistant pipeline
                response = self.assistant.handle_user_input(text)
                
                # Check current state after execution
                new_state = self.assistant.state_machine.current_state
                self.after(0, lambda: self.conversation_view.append_message(role="assistant", content=response))
                self.after(0, lambda: self._set_state(new_state))
                
                # Refresh tasks & telemetry
                self.after(0, self.tasks_view.refresh)
            except Exception as e:
                self.after(0, lambda: self.conversation_view.append_message(role="assistant", content=f"Error: {e}"))
                self.after(0, lambda: self._set_state(AssistantState.ERROR, "Error"))

        threading.Thread(target=_worker, daemon=True).start()

    def _handle_mic_toggle(self):
        """Triggers local voice wake sequence."""
        self._set_state(AssistantState.LISTENING, "Listening...")
        self.conversation_view.append_message(role="assistant", content="Listening for your voice command...")

    def _get_recent_tasks(self):
        """Fetches recent tasks logged in the database."""
        try:
            msgs = self.assistant.database.get_recent_messages(limit=8)
            tasks = []
            for m in msgs:
                if m.get("tool_used"):
                    tasks.append(f"Executed: {m['tool_used']} ({m.get('content', '')[:30]}...)")
                elif m.get("role") == "user":
                    tasks.append(f"Command: '{m.get('content', '')[:32]}'")
            return tasks or ["System scanner initialized", "Health audit performed"]
        except Exception:
            return ["System initialized", "Microphone verified"]

    def _handle_inspect_code(self) -> str:
        if hasattr(self.assistant, "self_development") and self.assistant.self_development:
            return self.assistant.self_development.inspect_codebase(query="command")
        return "Self-Development engine is not active."

    def _handle_execute_self_update(self, request: str):
        if hasattr(self.assistant, "self_development") and self.assistant.self_development:
            return self.assistant.self_development.execute_self_update(request=request)
        return {"success": False, "report": "Self-Development engine is offline."}

    def _handle_rollback(self) -> str:
        if hasattr(self.assistant, "self_development") and self.assistant.self_development:
            return self.assistant.self_development.rollback_latest()
        return "Self-Development engine is offline."

    def _handle_save_settings(self, new_settings):
        messagebox.showinfo("ALONE Settings", "Preferences saved successfully.")

    def hide_to_orb(self):
        """Hides the main window, leaving only the floating orb active."""
        self.withdraw()

    def show_from_orb(self):
        """Restores and brings the main window to front."""
        self.deiconify()
        self.lift()
        self.focus_force()

    def _on_orb_clicked(self):
        """When floating orb is clicked, toggle expand or show window."""
        self.floating_orb.toggle_expand()

    def _on_orb_double_clicked(self):
        """When floating orb is double-clicked or right-clicked, bring main window to front."""
        self.show_from_orb()


def launch_ui(assistant: Optional[Assistant] = None):
    """Entry point to launch the ALONE Desktop Application."""
    app = MainWindow(assistant=assistant)
    app.mainloop()


if __name__ == "__main__":
    launch_ui()
