"""Floating Window Subsystem for ALONE Live Voice Wave.

Provides a frameless, transparent, draggable window with state memory
and multi-monitor coordinate bounds validation.
"""

import os
import json
import tkinter as tk
from typing import Optional, Callable
from ui.theme import Theme


class FloatingWaveWindow(tk.Toplevel):
    """Frameless topmost floating window with persistent screen position."""

    STATE_FILE = os.path.join(
        os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))),
        "config",
        "ui_state.json"
    )

    def __init__(
        self,
        master: tk.Tk,
        default_size: int = 190,
        on_single_click: Optional[Callable[[], None]] = None,
        on_double_click: Optional[Callable[[], None]] = None
    ):
        super().__init__(master)
        self.on_single_click = on_single_click
        self.on_double_click = on_double_click

        self.size = default_size
        self.pos_x = 0
        self.pos_y = 0

        # Window styling
        self.overrideredirect(True)
        self.attributes("-topmost", True)
        self.configure(bg=Theme.BG_MAIN)

        # Mouse Drag Tracking
        self._drag_start_x = 0
        self._drag_start_y = 0
        self._moved = False

        self._load_position()
        self._bind_drag_events()

    def _load_position(self) -> None:
        """Loads previous window coordinates from ui_state.json or defaults to bottom right."""
        screen_w = self.winfo_screenwidth()
        screen_h = self.winfo_screenheight()
        default_x = screen_w - self.size - 40
        default_y = screen_h - self.size - 80

        if os.path.exists(self.STATE_FILE):
            try:
                with open(self.STATE_FILE, "r") as f:
                    data = json.load(f)
                    self.pos_x = data.get("x", default_x)
                    self.pos_y = data.get("y", default_y)
            except Exception:
                self.pos_x, self.pos_y = default_x, default_y
        else:
            self.pos_x, self.pos_y = default_x, default_y

        # Bounds validation
        self.pos_x = max(0, min(screen_w - self.size, self.pos_x))
        self.pos_y = max(0, min(screen_h - self.size, self.pos_y))
        self.geometry(f"{self.size}x{self.size}+{self.pos_x}+{self.pos_y}")

    def save_position(self) -> None:
        """Persists window coordinates to config/ui_state.json."""
        try:
            os.makedirs(os.path.dirname(self.STATE_FILE), exist_ok=True)
            with open(self.STATE_FILE, "w") as f:
                json.dump({"x": self.pos_x, "y": self.pos_y}, f)
        except Exception:
            pass

    def _bind_drag_events(self) -> None:
        self.bind("<Button-1>", self._on_mouse_down)
        self.bind("<B1-Motion>", self._on_mouse_drag)
        self.bind("<ButtonRelease-1>", self._on_mouse_release)
        self.bind("<Double-Button-1>", self._on_double_click)
        self.bind("<Button-2>", self._on_double_click)  # macOS right-click
        self.bind("<Button-3>", self._on_double_click)  # standard right-click

    def _on_mouse_down(self, event):
        self._drag_start_x = event.x
        self._drag_start_y = event.y
        self._moved = False

    def _on_mouse_drag(self, event):
        dx = event.x - self._drag_start_x
        dy = event.y - self._drag_start_y
        if abs(dx) > 3 or abs(dy) > 3:
            self._moved = True
            self.pos_x += dx
            self.pos_y += dy
            self.geometry(f"{self.size}x{self.size}+{self.pos_x}+{self.pos_y}")

    def _on_mouse_release(self, event):
        if self._moved:
            self.save_position()
        else:
            if self.on_single_click:
                self.on_single_click()

    def _on_double_click(self, event):
        if self.on_double_click:
            self.on_double_click()
