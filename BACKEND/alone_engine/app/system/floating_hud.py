#!/usr/bin/env python3
"""
ALONE Dynamic Floating Bottom Holographic Voice Wave HUD
Always-on-top translucent macOS dock overlay displaying real-time JARVIS voice wave,
active window target detection, speech-to-text feedback, and text-to-speech output
for every open window screen.
"""

import os
import sys
import math
import time
import json
import threading
import subprocess
import urllib.request
import urllib.parse
import tkinter as tk
from tkinter import font as tkfont


class JarvisFloatingBottomHUD:
    WIDTH = 680
    HEIGHT = 105

    def __init__(self, api_base: str = "http://127.0.0.1:8443"):
        self.api_base = api_base
        self.root = tk.Tk()
        self.root.title("ALONE // JARVIS VOICE DOCK")

        # Window management: Borderless, always-on-top, translucent
        self.root.overrideredirect(True)
        try:
            self.root.wm_attributes("-topmost", True)
            self.root.wm_attributes("-alpha", 0.94)
        except Exception:
            pass

        # Position at bottom-center of screen (elevated comfortably above macOS Dock)
        screen_w = self.root.winfo_screenwidth()
        screen_h = self.root.winfo_screenheight()
        pos_x = (screen_w - self.WIDTH) // 2
        pos_y = screen_h - self.HEIGHT - 85
        self.root.geometry(f"{self.WIDTH}x{self.HEIGHT}+{pos_x}+{pos_y}")
        self.root.configure(bg="#050811")
        self.root.update()

        # Apply native macOS AppKit all-spaces and topmost level configuration
        self._apply_macos_all_spaces_behavior()

        # Make window draggable
        self._drag_x = 0
        self._drag_y = 0
        self.root.bind("<ButtonPress-1>", self._start_drag)
        self.root.bind("<B1-Motion>", self._on_drag)

        # State tracking
        self.active_window = "Desktop"
        self.hud_status = "LISTENING FOR TASKS..."
        self.last_transcript = ""
        self.last_response = ""
        self.is_listening = True
        self.is_speaking = False
        self.audio_energy = 0.35
        self.anim_phase = 0.0
        self.is_running = True
        self._is_executing = False

        # Top frame with Canvas for holographic wave & telemetry
        self.canvas = tk.Canvas(
            self.root,
            width=self.WIDTH,
            height=72,
            bg="#050811",
            highlightthickness=1,
            highlightbackground="#00E5FF"
        )
        self.canvas.pack(fill=tk.BOTH, expand=True)

        # Bottom cybernetic quick-command bar frame
        self.cmd_frame = tk.Frame(self.root, bg="#080D1A", height=30)
        self.cmd_frame.pack(fill=tk.X, side=tk.BOTTOM, padx=2, pady=2)

        # Mic indicator badge
        self.mic_label = tk.Label(
            self.cmd_frame,
            text="🎙 REC",
            bg="#00E676",
            fg="#050811",
            font=("Menlo", 9, "bold"),
            padx=6,
            pady=2
        )
        self.mic_label.pack(side=tk.LEFT, padx=4)

        # Quick command entry
        self.cmd_entry = tk.Entry(
            self.cmd_frame,
            bg="#050811",
            fg="#00E5FF",
            insertbackground="#00E5FF",
            relief=tk.FLAT,
            font=("Menlo", 10),
            highlightthickness=1,
            highlightbackground="#005577"
        )
        self.cmd_entry.pack(side=tk.LEFT, fill=tk.X, expand=True, padx=4)
        self.cmd_entry.insert(0, "Type or say a command (e.g. 'search youtube for python tutorials')...")
        self.cmd_entry.bind("<FocusIn>", self._clear_placeholder)
        self.cmd_entry.bind("<Return>", self._submit_entry_command)

        # Action Buttons
        self.scroll_btn = tk.Button(
            self.cmd_frame,
            text="SCROLL ↓",
            bg="#003344",
            fg="#00E5FF",
            activebackground="#00E5FF",
            activeforeground="#050811",
            relief=tk.FLAT,
            font=("Menlo", 8, "bold"),
            command=self._quick_scroll_down
        )
        self.scroll_btn.pack(side=tk.LEFT, padx=2)

        self.wait_btn = tk.Button(
            self.cmd_frame,
            text="WAIT",
            bg="#332200",
            fg="#FFB300",
            activebackground="#FFB300",
            activeforeground="#050811",
            relief=tk.FLAT,
            font=("Menlo", 8, "bold"),
            command=lambda: self.send_command("wait")
        )
        self.wait_btn.pack(side=tk.LEFT, padx=2)

        self.cont_btn = tk.Button(
            self.cmd_frame,
            text="CONT",
            bg="#003311",
            fg="#00E676",
            activebackground="#00E676",
            activeforeground="#050811",
            relief=tk.FLAT,
            font=("Menlo", 8, "bold"),
            command=lambda: self.send_command("continue")
        )
        self.cont_btn.pack(side=tk.LEFT, padx=2)

        self.exec_btn = tk.Button(
            self.cmd_frame,
            text="EXECUTE",
            bg="#00E5FF",
            fg="#050811",
            activebackground="#00B0FF",
            activeforeground="#FFFFFF",
            relief=tk.FLAT,
            font=("Menlo", 8, "bold"),
            command=self._submit_entry_command
        )
        self.exec_btn.pack(side=tk.LEFT, padx=4)

        # Background synchronization thread
        self.sync_thread = threading.Thread(target=self._sync_loop, daemon=True)
        self.sync_thread.start()

        # Start animation and topmost enforcement loop
        self._animate()
        self._enforce_topmost()

    def _apply_macos_all_spaces_behavior(self):
        """Applies native macOS AppKit window level and multi-space collection behavior."""
        try:
            from AppKit import (
                NSApp,
                NSStatusWindowLevel,
                NSWindowCollectionBehaviorCanJoinAllSpaces,
                NSWindowCollectionBehaviorFullScreenAuxiliary,
                NSWindowCollectionBehaviorStationary,
                NSWindowCollectionBehaviorIgnoresCycle,
                NSApplicationActivationPolicyAccessory
            )
            # Make application an accessory so it doesn't fight for dock/app switcher focus
            NSApp.setActivationPolicy_(NSApplicationActivationPolicyAccessory)
            for win in NSApp.windows():
                # Level 25 (NSStatusWindowLevel) ensures it floats above all normal app windows
                win.setLevel_(NSStatusWindowLevel)
                # CanJoinAllSpaces + FullScreenAuxiliary makes it stay visible across ALL spaces and fullscreen apps
                win.setCollectionBehavior_(
                    NSWindowCollectionBehaviorCanJoinAllSpaces |
                    NSWindowCollectionBehaviorFullScreenAuxiliary |
                    NSWindowCollectionBehaviorStationary |
                    NSWindowCollectionBehaviorIgnoresCycle
                )
                win.setOpaque_(False)
                win.orderFrontRegardless()
        except Exception:
            pass

    def _enforce_topmost(self):
        """Periodically re-asserts topmost level so other apps never push the voice dock behind."""
        if not self.is_running:
            return
        try:
            self.root.lift()
            self.root.attributes("-topmost", True)
        except Exception:
            pass
        try:
            from AppKit import NSApp
            for win in NSApp.windows():
                win.orderFrontRegardless()
        except Exception:
            pass
        self.root.after(400, self._enforce_topmost)

    def _start_drag(self, event):
        self._drag_x = event.x
        self._drag_y = event.y

    def _on_drag(self, event):
        x = self.root.winfo_x() + (event.x - self._drag_x)
        y = self.root.winfo_y() + (event.y - self._drag_y)
        self.root.geometry(f"+{x}+{y}")

    def _clear_placeholder(self, event):
        if "Type or say a command" in self.cmd_entry.get():
            self.cmd_entry.delete(0, tk.END)

    def _quick_scroll_down(self):
        threading.Thread(target=self.send_command, args=("scroll down",), daemon=True).start()

    def _submit_entry_command(self, event=None):
        cmd = self.cmd_entry.get().strip()
        if cmd and "Type or say a command" not in cmd:
            self.cmd_entry.delete(0, tk.END)
            threading.Thread(target=self.send_command, args=(cmd,), daemon=True).start()

    def send_command(self, command_text: str):
        if self._is_executing or not command_text:
            return
        self._is_executing = True
        self.last_transcript = command_text
        self.hud_status = f"EXECUTING: {command_text[:35]}..."
        self.audio_energy = 0.85

        try:
            url = f"{self.api_base}/command"
            payload = json.dumps({"command": command_text, "speak_audio": True}).encode("utf-8")
            req = urllib.request.Request(url, data=payload, headers={"Content-Type": "application/json"})
            with urllib.request.urlopen(req, timeout=12) as resp:
                data = json.loads(resp.read().decode("utf-8"))
                reply = data.get("response", "Task completed.")
                self.last_response = reply
                self.hud_status = f"ALONE: {reply[:45]}"
                # Synthesize speech locally with macOS native say
                self.speak_text(reply)
        except Exception as e:
            self.hud_status = f"STATUS: {command_text}"
        finally:
            self._is_executing = False
            self.audio_energy = 0.35

    def speak_text(self, text: str):
        """Native macOS text-to-speech synthesis."""
        clean = text.replace('"', '\\"').replace("'", "")
        if sys.platform == "darwin" and clean:
            try:
                subprocess.Popen(["say", clean[:200]], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
            except Exception:
                pass

    def _sync_loop(self):
        """Polls frontmost application and ALONE voice state."""
        while self.is_running:
            try:
                # 1. Poll frontmost app
                url_app = f"{self.api_base}/front_window"
                req_app = urllib.request.Request(url_app)
                with urllib.request.urlopen(req_app, timeout=1.5) as resp:
                    d = json.loads(resp.read().decode("utf-8"))
                    app = d.get("frontmost_app", "")
                    if app and app != "Python":
                        self.active_window = app

                # 2. Poll live voice status
                url_voice = f"{self.api_base}/voice/status"
                req_voice = urllib.request.Request(url_voice)
                with urllib.request.urlopen(req_voice, timeout=1.5) as resp:
                    v = json.loads(resp.read().decode("utf-8"))
                    if v.get("last_transcript") and v.get("last_transcript") != self.last_transcript:
                        self.last_transcript = v.get("last_transcript")
                        self.hud_status = f"HEARING: {self.last_transcript[:40]}"
                        self.audio_energy = 0.75
                    if v.get("last_response") and v.get("last_response") != self.last_response:
                        self.last_response = v.get("last_response")
                    self.is_speaking = bool(v.get("is_speaking", False))
            except Exception:
                pass
            time.sleep(0.3)

    def _animate(self):
        if not self.is_running:
            return
        try:
            if not self.root.winfo_exists():
                return
            self.anim_phase += 0.14
            self.canvas.delete("all")
        except Exception:
            return

        c_width = self.WIDTH
        c_height = 72

        # Outer cybernetic border
        self.canvas.create_rectangle(
            2, 2, c_width - 2, c_height - 2,
            outline="#00E5FF", width=1
        )
        # Corner neon accents
        self.canvas.create_line(2, 2, 35, 2, fill="#00E676", width=3)
        self.canvas.create_line(2, 2, 2, 20, fill="#00E676", width=3)
        self.canvas.create_line(c_width - 35, 2, c_width - 2, 2, fill="#00E676", width=3)
        self.canvas.create_line(c_width - 2, 2, c_width - 2, 20, fill="#00E676", width=3)

        # Header Badge & Active Target Window
        target_display = f"TARGET: {self.active_window.upper()}"
        self.canvas.create_text(
            12, 14,
            text=f"● {target_display}",
            fill="#00E676",
            anchor="w",
            font=("Menlo", 10, "bold")
        )

        # Close button
        close_id = self.canvas.create_text(
            c_width - 14, 14,
            text="✕",
            fill="#FF5252",
            anchor="e",
            font=("Menlo", 11, "bold")
        )
        self.canvas.tag_bind(close_id, "<Button-1>", lambda e: self.close())

        # Live Status / Speech-to-Text bubble in the top right
        status_display = self.hud_status
        self.canvas.create_text(
            c_width - 32, 14,
            text=status_display[:50],
            fill="#80D8FF",
            anchor="e",
            font=("Menlo", 9)
        )

        # Dynamic Holographic Voice Wave Visualizer
        center_y = 44
        wave_width = c_width - 24
        start_x = 12

        # Adjust amplitude based on activity
        amp_scale = 1.0 if not self._is_executing else 1.6
        if self.is_speaking:
            amp_scale = 1.8

        # Wave 1: Core Cyan Frequency
        points1 = []
        for i in range(0, wave_width, 4):
            x = start_x + i
            norm_x = i / wave_width
            envelope = math.sin(norm_x * math.pi)
            y = center_y + math.sin(norm_x * 14 + self.anim_phase) * (14 * amp_scale) * envelope
            points1.extend([x, y])

        if len(points1) >= 4:
            self.canvas.create_line(points1, fill="#00E5FF", width=2, smooth=True)

        # Wave 2: Harmonic Emerald Frequency
        points2 = []
        for i in range(0, wave_width, 4):
            x = start_x + i
            norm_x = i / wave_width
            envelope = math.sin(norm_x * math.pi)
            y = center_y + math.cos(norm_x * 9 - self.anim_phase * 1.2) * (10 * amp_scale) * envelope
            points2.extend([x, y])

        if len(points2) >= 4:
            self.canvas.create_line(points2, fill="#00E676", width=2, smooth=True)

        # Wave 3: High-Frequency Gold Resonator
        points3 = []
        for i in range(0, wave_width, 6):
            x = start_x + i
            norm_x = i / wave_width
            envelope = math.sin(norm_x * math.pi)
            y = center_y + math.sin(norm_x * 24 + self.anim_phase * 1.8) * (6 * amp_scale) * envelope
            points3.extend([x, y])

        if len(points3) >= 4:
            self.canvas.create_line(points3, fill="#FFB300", width=1, smooth=True)

        # Center Arc Reactor Core
        self.canvas.create_oval(
            c_width // 2 - 10, center_y - 10,
            c_width // 2 + 10, center_y + 10,
            outline="#00E5FF", width=2
        )
        core_fill = "#00E676" if not self._is_executing else "#00E5FF"
        self.canvas.create_oval(
            c_width // 2 - 4, center_y - 4,
            c_width // 2 + 4, center_y + 4,
            fill=core_fill, outline=core_fill
        )

        # Schedule next frame (~30 FPS)
        self.root.after(33, self._animate)

    def close(self):
        self.is_running = False
        try:
            self.root.destroy()
        except Exception:
            pass


if __name__ == "__main__":
    app = JarvisFloatingBottomHUD()
    app.root.mainloop()
