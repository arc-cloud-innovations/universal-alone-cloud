"""ALONE UI Theme and Design System.

Defines high-fidelity modern dark tokens, colors, typography,
and state indicator styles.
"""

from dataclasses import dataclass
from typing import Dict
from app.core.state import AssistantState


@dataclass(frozen=True)
class ThemeColors:
    # Base backgrounds
    BG_MAIN: str = "#0D1117"        # Deep obsidian
    BG_CARD: str = "#161B22"        # Elevated card surface
    BG_CARD_HOVER: str = "#21262D"  # Subtle hover state
    BG_INPUT: str = "#090D12"       # Inset input background
    BORDER: str = "#30363D"         # Divider & card border
    BORDER_ACCENT: str = "#58A6FF"  # Focused border

    # Text hierarchy
    TEXT_PRIMARY: str = "#F0F6FC"   # Bright white
    TEXT_SECONDARY: str = "#8B949E" # Muted label
    TEXT_MUTED: str = "#6E7681"     # Dim placeholder

    # Vibrant Accents
    CYAN: str = "#00E5FF"           # Glowing Jarvis/Core cyan
    VIOLET: str = "#7C4DFF"         # Deep intelligence violet
    GREEN: str = "#00E676"          # Verified / Active green
    AMBER: str = "#FFD600"          # Warning / Processing amber
    CORAL: str = "#FF5252"          # Error / Rollback coral
    BLUE: str = "#58A6FF"           # Standard link/accent blue

    # Live Voice Wave Specific Palette (Reference Inspiration)
    WAVE_PURPLE: str = "#7C4DFF"    # Deep electric purple wave
    WAVE_PINK: str = "#FF2A85"      # Radiant neon pink/magenta wave
    WAVE_ORANGE: str = "#FF9100"    # Vibrant sunset orange wave
    WAVE_WHITE: str = "#FFFFFF"     # Luminescent center wave
    WAVE_CYAN: str = "#00E5FF"      # Electric cyan detail wave
    WAVE_BG: str = "#080B10"        # Deep transparent space background

    # Orb state glow colors
    STATE_COLORS: Dict[str, str] = None


Theme = ThemeColors()

# Mapping AssistantState to glow colors
STATE_COLORS: Dict[AssistantState, str] = {
    AssistantState.IDLE: "#58A6FF",        # Calm azure breathing
    AssistantState.ACTIVE: "#00E5FF",      # Bright Jarvis cyan
    AssistantState.LISTENING: "#00E676",   # Active listening emerald
    AssistantState.THINKING: "#7C4DFF",    # Deep reasoning violet
    AssistantState.EXECUTING: "#FFD600",   # Active work amber
    AssistantState.VERIFYING: "#00E5FF",   # Verification cyan
    AssistantState.RESPONDING: "#00E5FF",  # Voice speaking cyan
    AssistantState.SLEEPING: "#484F58",    # Dim dormant grey
    AssistantState.ERROR: "#FF5252",       # Alert coral red
}

# Typography
FONT_FAMILY = "Helvetica Neue"
FONT_HERO = (FONT_FAMILY, 24, "bold")
FONT_TITLE = (FONT_FAMILY, 18, "bold")
FONT_SUBTITLE = (FONT_FAMILY, 14, "bold")
FONT_BODY = (FONT_FAMILY, 12, "normal")
FONT_BODY_BOLD = (FONT_FAMILY, 12, "bold")
FONT_SMALL = (FONT_FAMILY, 10, "normal")
FONT_CODE = ("Menlo", 11, "normal")
