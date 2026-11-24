"""
ALONE Dynamic UI Control Engine - UI Observer Interface
Re-exports ScreenObserver for backward compatibility.
"""

from app.ui_control.screen_observer import ScreenObserver, UIObserver

__all__ = ["ScreenObserver", "UIObserver"]
