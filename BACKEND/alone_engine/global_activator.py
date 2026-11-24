"""
ALONE Global Activator & Hotkey Subsystem
=========================================
Provides system-wide activation for ALONE across macOS:
  - Local Wake-Word activation integration ("Hey ALONE")
  - System-wide native global hotkey listener (Option + Space)
  - Seamless presentation of the floating cybernetic overlay
  - Audio chime feedback (Tink.aiff)
  - Zero application focus stealing
"""

import os
import time
import subprocess
import threading
from typing import Optional, Callable, Dict, Any

from app.wake.detector import WakeDetector, play_macos_chime
from session_controller import session_controller, AssistantSystemState
from system_context import get_active_system_context, check_all_permissions
from floating_overlay import floating_overlay


class GlobalActivator:
    """Coordinates system-wide activation via hotkey, wake word, or IPC triggers."""

    _instance: Optional["GlobalActivator"] = None
    _lock = threading.Lock()

    def __init__(self):
        self.wake_detector = WakeDetector(wake_phrase="Hey ALONE")
        self.overlay = floating_overlay
        self.hotkey_thread: Optional[threading.Thread] = None
        self.hotkey_running = False
        self.hotkey_enabled = True
        self.wake_enabled = True
        self._last_trigger_time = 0.0
        self._on_wake_callbacks: list[Callable[[Dict[str, Any]], None]] = []

    @classmethod
    def get_instance(cls) -> "GlobalActivator":
        with cls._lock:
            if cls._instance is None:
                cls._instance = cls()
            return cls._instance

    def register_wake_callback(self, cb: Callable[[Dict[str, Any]], None]):
        """Registers a callback when wake word or hotkey triggers."""
        self._on_wake_callbacks.append(cb)

    def trigger_activation(
        self,
        source: str = "voice",
        matched_phrase: str = "Hey ALONE",
        command_payload: str = ""
    ) -> Dict[str, Any]:
        """
        Activates ALONE system-wide:
        1. Rate-limit debounces duplicate triggers within 300ms
        2. Plays subtle activation chime
        3. Captures frontmost window and screen context
        4. Activates session state machine
        5. Displays floating overlay on the active screen
        """
        now = time.time()
        if now - self._last_trigger_time < 0.35:
            return {"status": "debounced", "session_active": True}
        self._last_trigger_time = now

        # 1. Native macOS chime feedback
        play_macos_chime("Tink")

        # 2. Inspect active environment context
        context = get_active_system_context()
        active_app = context.get("active_app", "Desktop")
        window_title = context.get("window_title", "")

        # 3. Activate session in controller
        session = session_controller.activate_wake(
            matched_phrase=matched_phrase or "Hey ALONE",
            source=source,
            initial_context=context
        )

        # 4. Display or update floating overlay
        display_sub = f"Listening on {active_app}..." if not command_payload else f"Processing: {command_payload}"
        try:
            self.overlay.show(
                active_app=active_app,
                state="LISTENING",
                text=display_sub
            )
        except Exception as e:
            print(f"[GlobalActivator] Overlay notice: {e}")

        # 5. Notify any registered callbacks
        trigger_payload = {
            "source": source,
            "matched_phrase": matched_phrase,
            "command": command_payload,
            "context": context,
            "session": session.to_dict()
        }
        for cb in self._on_wake_callbacks:
            try:
                cb(trigger_payload)
            except Exception as e:
                print(f"[GlobalActivator] Callback error: {e}")

        return {
            "status": "activated",
            "source": source,
            "matched_phrase": matched_phrase,
            "context": context,
            "session_active": True
        }

    def start_global_hotkey_listener(self):
        """Starts a background monitor for Option + Space (Keycode 49 + Option flag)."""
        if self.hotkey_running:
            return

        def _hotkey_worker():
            try:
                import AppKit
                import Foundation

                self.hotkey_running = True
                print("[GlobalActivator] Registering native macOS global hotkey monitor (Option + Space)...")

                def key_event_handler(event):
                    if not self.hotkey_enabled:
                        return
                    try:
                        # Space key code is 49
                        # Option key flag: NSAlternateKeyMask (1 << 19 = 524288)
                        flags = event.modifierFlags()
                        is_option = (flags & AppKit.NSEventModifierFlagOption) != 0
                        is_cmd = (flags & AppKit.NSEventModifierFlagCommand) != 0
                        is_control = (flags & AppKit.NSEventModifierFlagControl) != 0

                        # Match Option + Space (ignoring caps lock or other masks)
                        if event.keyCode() == 49 and is_option and not is_control:
                            print("[GlobalActivator] Global hotkey detected: Option + Space!")
                            self.trigger_activation(source="global_hotkey", matched_phrase="Option+Space")
                    except Exception as err:
                        print(f"[GlobalActivator] Key handler error: {err}")

                mask = AppKit.NSEventMaskKeyDown
                monitor = AppKit.NSEvent.addGlobalMonitorForEventsMatchingMask_handler_(mask, key_event_handler)
                if not monitor:
                    print("[GlobalActivator] Warning: Unable to register global monitor. Check Accessibility permissions.")
                    return

                print("[GlobalActivator] Global hotkey listener active. Pumping NSRunLoop.")
                run_loop = Foundation.NSRunLoop.currentRunLoop()
                while self.hotkey_running:
                    run_loop.runMode_beforeDate_(
                        Foundation.NSDefaultRunLoopMode,
                        Foundation.NSDate.dateWithTimeIntervalSinceNow_(0.5)
                    )
            except Exception as ex:
                print(f"[GlobalActivator] Global hotkey exception: {ex}")
            finally:
                self.hotkey_running = False

        self.hotkey_thread = threading.Thread(target=_hotkey_worker, name="ALONE_GlobalHotkeyThread", daemon=True)
        self.hotkey_thread.start()

    def stop_global_hotkey_listener(self):
        """Stops the hotkey listener worker."""
        self.hotkey_running = False


# Module-level singleton
global_activator = GlobalActivator.get_instance()
