"""
ALONE Native macOS Floating Overlay Window
==========================================
Creates a frameless, non-activating, always-on-top floating HUD window on macOS:
  - Stays above ANY active application (Chrome, VS Code, Safari, Finder, Desktop, etc.)
  - Does NOT steal keyboard or mouse focus (NSWindowStyleMaskNonactivatingPanel)
  - Visible across all virtual desktop spaces and fullscreen apps (canJoinAllSpaces)
  - Shows dynamic active app context badge: [ACTIVE: GOOGLE CHROME]
  - Shows reactive assistant state: LISTENING, THINKING, OBSERVING, PLANNING, WORKING, SPEAKING, COMPLETE
  - Displays spoken transcription / action text
  - Draggable anywhere on screen
  - Multi-monitor placement: positions automatically on the active display
"""

import os
import threading
from typing import Optional, Any

try:
    import AppKit
    from PyObjCTools import AppHelper
    HAS_APPKIT = True
except ImportError:
    AppKit = None
    AppHelper = None
    HAS_APPKIT = False


class NativeFloatingOverlay:
    """Native macOS Cocoa Floating Panel for ALONE."""

    def __init__(self, width: int = 460, height: int = 110):
        self.width = width
        self.height = height
        self.panel: Optional[Any] = None
        self.app_label: Optional[Any] = None
        self.state_label: Optional[Any] = None
        self.text_label: Optional[Any] = None
        self.is_visible = False
        self._lock = threading.Lock()
        if HAS_APPKIT:
            self._setup_overlay()

    def _setup_overlay(self):
        """Initializes the NSPanel on macOS."""
        if not HAS_APPKIT or not AppKit:
            return
        try:
            # Ensure NSApplication is initialized in daemon/script
            AppKit.NSApplication.sharedApplication()

            # Calculate default screen placement (bottom-right of primary screen)
            screen = AppKit.NSScreen.mainScreen()
            sf = screen.frame() if screen else AppKit.NSMakeRect(0, 0, 1920, 1080)
            x = sf.size.width - self.width - 36
            y = 48  # Cocoa origin is bottom-left

            rect = AppKit.NSMakeRect(x, y, self.width, self.height)
            mask = AppKit.NSWindowStyleMaskBorderless | AppKit.NSWindowStyleMaskNonactivatingPanel
            self.panel = AppKit.NSPanel.alloc().initWithContentRect_styleMask_backing_defer_(
                rect, mask, AppKit.NSBackingStoreBuffered, False
            )

            # Window presentation properties
            self.panel.setLevel_(AppKit.NSFloatingWindowLevel)
            self.panel.setOpaque_(False)
            self.panel.setBackgroundColor_(
                AppKit.NSColor.colorWithCalibratedRed_green_blue_alpha_(0.03, 0.05, 0.09, 0.94)
            )
            self.panel.setHasShadow_(True)
            self.panel.setMovableByWindowBackground_(True)
            self.panel.setCollectionBehavior_(
                AppKit.NSWindowCollectionBehaviorCanJoinAllSpaces |
                AppKit.NSWindowCollectionBehaviorFullScreenAuxiliary
            )

            # Root Content View
            content_view = self.panel.contentView()
            content_view.setWantsLayer_(True)
            layer = content_view.layer()
            if layer:
                layer.setCornerRadius_(12.0)
                layer.setBorderWidth_(1.2)
                # Border cyan glow
                border_color = AppKit.NSColor.colorWithCalibratedRed_green_blue_alpha_(0.0, 0.9, 1.0, 0.4)
                layer.setBorderColor_(border_color.CGColor())

            # 1. Header: Active App Context Badge
            self.app_label = AppKit.NSTextField.alloc().initWithFrame_(
                AppKit.NSMakeRect(16, self.height - 30, 240, 18)
            )
            self.app_label.setBezeled_(False)
            self.app_label.setDrawsBackground_(False)
            self.app_label.setEditable_(False)
            self.app_label.setSelectable_(False)
            self.app_label.setFont_(AppKit.NSFont.monospacedSystemFontOfSize_weight_(10.0, AppKit.NSFontWeightBold))
            self.app_label.setTextColor_(
                AppKit.NSColor.colorWithCalibratedRed_green_blue_alpha_(0.0, 0.9, 1.0, 0.9)
            )
            self.app_label.setStringValue_("[ALONE // ACTIVE: DESKTOP]")
            content_view.addSubview_(self.app_label)

            # 2. State Badge
            self.state_label = AppKit.NSTextField.alloc().initWithFrame_(
                AppKit.NSMakeRect(self.width - 150, self.height - 30, 134, 18)
            )
            self.state_label.setBezeled_(False)
            self.state_label.setDrawsBackground_(False)
            self.state_label.setEditable_(False)
            self.state_label.setSelectable_(False)
            self.state_label.setAlignment_(AppKit.NSTextAlignmentRight)
            self.state_label.setFont_(AppKit.NSFont.monospacedSystemFontOfSize_weight_(10.0, AppKit.NSFontWeightBold))
            self.state_label.setTextColor_(
                AppKit.NSColor.colorWithCalibratedRed_green_blue_alpha_(0.0, 0.9, 0.46, 1.0)
            )
            self.state_label.setStringValue_("● LISTENING")
            content_view.addSubview_(self.state_label)

            # 3. Live Subtitle / Directive Transcript
            self.text_label = AppKit.NSTextField.alloc().initWithFrame_(
                AppKit.NSMakeRect(16, 14, self.width - 32, 46)
            )
            self.text_label.setBezeled_(False)
            self.text_label.setDrawsBackground_(False)
            self.text_label.setEditable_(False)
            self.text_label.setSelectable_(False)
            self.text_label.setFont_(AppKit.NSFont.systemFontOfSize_weight_(12.5, AppKit.NSFontWeightMedium))
            self.text_label.setTextColor_(
                AppKit.NSColor.colorWithCalibratedRed_green_blue_alpha_(0.85, 0.93, 1.0, 0.95)
            )
            self.text_label.setStringValue_("Say 'Open Chrome and search for YouTube'...")
            content_view.addSubview_(self.text_label)

        except Exception:
            self.panel = None

    def show(self, active_app: str = "Desktop", state: str = "LISTENING", text: str = ""):
        """Positions overlay on the active screen and displays it above all windows."""
        if not self.panel:
            return

        def _do_show():
            with self._lock:
                # Update Context
                if self.app_label:
                    self.app_label.setStringValue_(f"[ALONE // {active_app.upper()}]")
                if self.state_label:
                    color = self._get_state_color(state)
                    self.state_label.setTextColor_(color)
                    self.state_label.setStringValue_(f"● {state.upper()}")
                if self.text_label:
                    self.text_label.setStringValue_(text or "Listening for your command...")

                # Position on active screen if multi-monitor
                try:
                    screen = AppKit.NSScreen.mainScreen()
                    if screen:
                        sf = screen.frame()
                        target_x = sf.origin.x + sf.size.width - self.width - 36
                        target_y = sf.origin.y + 48
                        self.panel.setFrameOrigin_(AppKit.NSMakePoint(target_x, target_y))
                except Exception:
                    pass

                self.panel.orderFrontRegardless()
                self.is_visible = True

        if threading.current_thread() is threading.main_thread():
            _do_show()
        else:
            AppHelper.callAfter(_do_show)

    def set_state(self, state: str, text: Optional[str] = None):
        """Updates the state badge and spoken subtitle in real-time."""
        if not self.panel or not self.is_visible:
            return

        def _do_update():
            with self._lock:
                if self.state_label:
                    color = self._get_state_color(state)
                    self.state_label.setTextColor_(color)
                    self.state_label.setStringValue_(f"● {state.upper()}")
                if text and self.text_label:
                    self.text_label.setStringValue_(text)

        if threading.current_thread() is threading.main_thread():
            _do_update()
        else:
            AppHelper.callAfter(_do_update)

    def hide(self):
        """Hides the floating panel smoothly without destroying the window."""
        if not self.panel:
            return

        def _do_hide():
            with self._lock:
                self.panel.orderOut_(None)
                self.is_visible = False

        if threading.current_thread() is threading.main_thread():
            _do_hide()
        else:
            AppHelper.callAfter(_do_hide)

    def _get_state_color(self, state: str) -> Any:
        if not HAS_APPKIT:
            return None
        st = state.upper()
        if st in ["LISTENING", "WAKE_DETECTED"]:
            return AppKit.NSColor.colorWithCalibratedRed_green_blue_alpha_(0.0, 0.9, 1.0, 1.0)
        elif st in ["THINKING", "PLANNING"]:
            return AppKit.NSColor.colorWithCalibratedRed_green_blue_alpha_(1.0, 0.6, 0.0, 1.0)
        elif st in ["WORKING", "OBSERVING", "VERIFYING", "COMPLETE"]:
            return AppKit.NSColor.colorWithCalibratedRed_green_blue_alpha_(0.0, 0.9, 0.46, 1.0)
        elif st == "SPEAKING":
            return AppKit.NSColor.colorWithCalibratedRed_green_blue_alpha_(0.3, 0.65, 1.0, 1.0)
        elif st == "ERROR":
            return AppKit.NSColor.colorWithCalibratedRed_green_blue_alpha_(1.0, 0.3, 0.3, 1.0)
        return AppKit.NSColor.colorWithCalibratedRed_green_blue_alpha_(0.7, 0.7, 0.7, 0.8)


# Global singleton overlay
floating_overlay = NativeFloatingOverlay()
