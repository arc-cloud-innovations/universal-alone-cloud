"""ALONE Live Voice Wave Component.

Master visual voice-wave interface combining parametric curve animation,
real-time audio amplitude reactivity, multi-layer rendering, and persistent
draggable overlay behavior.
"""

import tkinter as tk
from typing import Optional, Callable
from ui.theme import Theme
from ui.floating_orb.wave_state import WaveState, map_assistant_state_to_wave
from ui.floating_orb.wave_animation import WaveAnimationEngine
from ui.floating_orb.wave_renderer import WaveRenderer
from ui.floating_orb.floating_window import FloatingWaveWindow
from app.voice.audio_visualizer import get_audio_visualizer
from app.core.state import AssistantState


class AloneLiveVoiceWave(FloatingWaveWindow):
    """Futuristic, audio-reactive Live Voice Wave interface for ALONE."""

    COMPACT_SIZE = 160
    EXPANDED_SIZE = 220

    def __init__(
        self,
        master: tk.Tk,
        on_click_callback: Optional[Callable[[], None]] = None,
        on_double_click_callback: Optional[Callable[[], None]] = None
    ):
        super().__init__(
            master=master,
            default_size=self.COMPACT_SIZE,
            on_single_click=self._handle_click,
            on_double_click=on_double_click_callback
        )
        self.external_click_cb = on_click_callback

        # Visual Components
        self.canvas = tk.Canvas(
            self,
            width=self.size,
            height=self.size,
            bg=Theme.BG_MAIN,
            highlightthickness=0
        )
        self.canvas.pack(fill=tk.BOTH, expand=True)

        # Physics & Rendering
        self.engine = WaveAnimationEngine(sample_points=64)
        self.renderer = WaveRenderer(self.canvas)

        # State tracking
        self.wave_state = WaveState.IDLE
        self.status_text: Optional[str] = None
        self.task_detail: Optional[str] = None
        self.is_expanded = False
        self._is_running = True

        # Subscribe to audio visualizer
        self.audio_viz = get_audio_visualizer()
        self.audio_viz.add_listener(self.engine.set_audio_level)

        # Forward drag events from canvas to window
        self.canvas.bind("<Button-1>", self._on_mouse_down)
        self.canvas.bind("<B1-Motion>", self._on_mouse_drag)
        self.canvas.bind("<ButtonRelease-1>", self._on_mouse_release)
        self.canvas.bind("<Double-Button-1>", self._on_double_click)
        self.canvas.bind("<Button-2>", self._on_double_click)
        self.canvas.bind("<Button-3>", self._on_double_click)

        self._start_animation_loop()

    def set_state(
        self,
        state: AssistantState | WaveState,
        message: Optional[str] = None,
        task_detail: Optional[str] = None
    ) -> None:
        """Sets the wave visual state and optional caption."""
        if isinstance(state, AssistantState):
            self._assistant_state = state
            self.wave_state = map_assistant_state_to_wave(state)
        else:
            self.wave_state = state
            self._assistant_state = None

        self.status_text = message
        self.task_detail = task_detail

        # Auto-expand during active speech or complex tasks
        if self.wave_state in {WaveState.LISTENING, WaveState.THINKING, WaveState.WORKING, WaveState.SPEAKING}:
            if not self.is_expanded:
                self.expand()
        elif self.wave_state in {WaveState.IDLE, WaveState.SLEEPING}:
            if self.is_expanded:
                self.collapse()

    def expand(self) -> None:
        """Expands the wave window into full mode."""
        if not self.is_expanded:
            self.is_expanded = True
            self.size = self.EXPANDED_SIZE
            self.geometry(f"{self.size}x{self.size}+{self.pos_x}+{self.pos_y}")
            self.canvas.config(width=self.size, height=self.size)

    def collapse(self) -> None:
        """Collapses the wave window into compact mode."""
        if self.is_expanded:
            self.is_expanded = False
            self.size = self.COMPACT_SIZE
            self.geometry(f"{self.size}x{self.size}+{self.pos_x}+{self.pos_y}")
            self.canvas.config(width=self.size, height=self.size)

    @property
    def current_state(self) -> AssistantState:
        """Returns the corresponding AssistantState for compatibility."""
        if getattr(self, "_assistant_state", None) is not None:
            return self._assistant_state
        from ui.floating_orb.wave_state import ASSISTANT_TO_WAVE_MAP
        for a_state, w_state in ASSISTANT_TO_WAVE_MAP.items():
            if w_state == self.wave_state:
                return a_state
        return AssistantState.IDLE

    def toggle_expand(self) -> None:
        """Toggles between compact and expanded wave modes."""
        if self.is_expanded:
            self.collapse()
        else:
            self.expand()

    def _handle_click(self) -> None:
        if self.external_click_cb:
            self.external_click_cb()
        else:
            self.toggle_expand()

    def _start_animation_loop(self) -> None:
        """Advances wave physics and renders frames smoothly."""
        if not self._is_running:
            return

        # Adaptive framerate: 30-40ms in active mode, 100ms in sleep mode
        interval = 100 if self.wave_state == WaveState.SLEEPING else 35

        self.engine.update(dt=0.06)

        center_x = self.size / 2.0
        center_y = self.size / 2.0
        base_radius = 42.0 if self.is_expanded else 32.0

        layers = self.engine.compute_wave_layers(
            center_x=center_x,
            center_y=center_y,
            base_radius=base_radius,
            state=self.wave_state
        )

        self.renderer.render(
            layers=layers,
            center_x=center_x,
            center_y=center_y,
            state=self.wave_state,
            status_text=self.status_text,
            task_detail=self.task_detail
        )

        self.after(interval, self._start_animation_loop)

    def destroy(self) -> None:
        self._is_running = False
        self.audio_viz.remove_listener(self.engine.set_audio_level)
        super().destroy()
