"""Multi-Layer Canvas Wave Renderer for ALONE Live Voice Wave.

Renders harmonic flowing curves, ambient radial glows, and central identity
text according to the visual design specification.
"""

import tkinter as tk
from typing import Dict, List, Tuple, Optional
from ui.theme import Theme, FONT_HERO, FONT_SUBTITLE, FONT_BODY_BOLD, FONT_SMALL
from ui.floating_orb.wave_state import WaveState


class WaveRenderer:
    """Draws multi-layered dynamic flowing wave curves and central identity on a Tkinter canvas."""

    def __init__(self, canvas: tk.Canvas):
        self.canvas = canvas

    def render(
        self,
        layers: Dict[str, List[Tuple[float, float]]],
        center_x: float,
        center_y: float,
        state: WaveState,
        status_text: Optional[str] = None,
        task_detail: Optional[str] = None
    ) -> None:
        """Renders complete wave visual stack."""
        self.canvas.delete("all")

        # 1. Background glow circles based on state
        if state == WaveState.ERROR:
            glow_color = Theme.CORAL
            core_color = Theme.CORAL
        elif state == WaveState.COMPLETE:
            glow_color = Theme.GREEN
            core_color = Theme.GREEN
        elif state == WaveState.SLEEPING:
            glow_color = Theme.BORDER
            core_color = Theme.TEXT_MUTED
        else:
            glow_color = Theme.WAVE_PURPLE
            core_color = Theme.WAVE_CYAN

        # Ambient backdrop circle
        r_back = 48
        self.canvas.create_oval(
            center_x - r_back, center_y - r_back,
            center_x + r_back, center_y + r_back,
            fill=Theme.WAVE_BG, outline=Theme.BORDER, width=1
        )

        # 2. Render Layer 1: Undulating Purple Wave
        self._draw_curve(layers.get("purple", []), Theme.WAVE_PURPLE, width=2)

        # 3. Render Layer 2: Radiant Pink Wave
        self._draw_curve(layers.get("pink", []), Theme.WAVE_PINK, width=2)

        # 4. Render Layer 3: Vibrant Orange Wave
        self._draw_curve(layers.get("orange", []), Theme.WAVE_ORANGE, width=1)

        # 5. Render Layer 4: Luminescent White/Cyan Core Wave
        self._draw_curve(layers.get("white", []), Theme.WAVE_WHITE, width=2)

        # 6. Center ALONE Identity
        self.canvas.create_text(
            center_x, center_y - 6,
            text="ALONE",
            font=FONT_BODY_BOLD,
            fill=Theme.TEXT_PRIMARY,
            anchor="center"
        )

        # 7. State / Status Subtitle
        display_state = status_text or {
            WaveState.IDLE: "",
            WaveState.LISTENING: "LISTENING",
            WaveState.THINKING: "THINKING",
            WaveState.WORKING: "WORKING",
            WaveState.SPEAKING: "SPEAKING",
            WaveState.COMPLETE: "DONE",
            WaveState.SLEEPING: "SLEEPING",
            WaveState.ERROR: "ALERT",
            WaveState.VERIFYING: "VERIFYING",
            WaveState.UPDATING: "UPDATING",
        }.get(state, state.value)

        if display_state:
            # Choose color indicator
            state_color = {
                WaveState.LISTENING: Theme.GREEN,
                WaveState.THINKING: Theme.VIOLET,
                WaveState.WORKING: Theme.AMBER,
                WaveState.SPEAKING: Theme.WAVE_CYAN,
                WaveState.COMPLETE: Theme.GREEN,
                WaveState.ERROR: Theme.CORAL,
                WaveState.SLEEPING: Theme.TEXT_MUTED,
            }.get(state, Theme.TEXT_SECONDARY)

            self.canvas.create_text(
                center_x, center_y + 10,
                text=display_state,
                font=FONT_SMALL,
                fill=state_color,
                anchor="center"
            )

        # 8. Optional Task Detail Caption
        if task_detail:
            caption = task_detail[:24] + "..." if len(task_detail) > 24 else task_detail
            self.canvas.create_text(
                center_x, center_y + 24,
                text=caption,
                font=FONT_SMALL,
                fill=Theme.TEXT_MUTED,
                anchor="center"
            )

    def _draw_curve(self, points: List[Tuple[float, float]], color: str, width: int = 1) -> None:
        """Draws a smooth closed bezier/spline curve connecting coordinate points."""
        if len(points) < 4:
            return

        flat_coords = []
        for x, y in points:
            flat_coords.extend([x, y])

        self.canvas.create_line(
            *flat_coords,
            fill=color,
            width=width,
            smooth=True,
            capstyle=tk.ROUND,
            joinstyle=tk.ROUND
        )
