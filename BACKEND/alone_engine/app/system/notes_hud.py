#!/usr/bin/env python3
"""
ALONE Notes Agent - Dual-Frame Screen Controller HUD
1. Red Frame Area: Interactive Bottom Voice Wave Dock (STT, TTS, animated wave, command execution)
2. Green Frame Area: Notes Window Screen Tools Discovery & Natural Commands Panel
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


class NotesAgentHUD:
    """Manages the Red Frame Voice Wave Dock and Green Frame Tools Panel."""

    API_BASE = "http://127.0.0.1:8443"

    def __init__(self):
        # -------------------------------------------------------------
        # 1. Main Window: Red Frame - Bottom Voice Wave Dock
        # -------------------------------------------------------------
        self.root = tk.Tk()
        self.root.title("ALONE // NOTES VOICE DOCK (RED FRAME)")
        self.root.overrideredirect(True)

        try:
            self.root.wm_attributes("-topmost", True)
            self.root.wm_attributes("-alpha", 0.95)
        except Exception:
            pass

        screen_w = self.root.winfo_screenwidth()
        screen_h = self.root.winfo_screenheight()

        # Red frame geometry: Bottom Center of the screen
        self.dock_w = 640
        self.dock_h = 100
        self.dock_x = (screen_w - self.dock_w) // 2 - 40
        self.dock_y = screen_h - self.dock_h - 75
        self.root.geometry(f"{self.dock_w}x{self.dock_h}+{self.dock_x}+{self.dock_y}")
        self.root.configure(bg="#050811")

        # Make root window draggable
        self._drag_x = 0
        self._drag_y = 0
        self.root.bind("<ButtonPress-1>", self._start_drag)
        self.root.bind("<B1-Motion>", self._on_drag)

        # -------------------------------------------------------------
        # 2. Tools Window: Green Frame - Bottom Right Tools Panel
        # -------------------------------------------------------------
        self.tools_win = tk.Toplevel(self.root)
        self.tools_win.title("ALONE // NOTES TOOLS & COMMANDS (GREEN FRAME)")
        self.tools_win.overrideredirect(True)

        try:
            self.tools_win.wm_attributes("-topmost", True)
            self.tools_win.wm_attributes("-alpha", 0.94)
        except Exception:
            pass

        # Green frame geometry: Bottom Right of screen
        self.tools_w = 340
        self.tools_h = 420
        self.tools_x = screen_w - self.tools_w - 40
        self.tools_y = screen_h - self.tools_h - 80
        self.tools_win.geometry(f"{self.tools_w}x{self.tools_h}+{self.tools_x}+{self.tools_y}")
        self.tools_win.configure(bg="#060B18")

        # Make tools window draggable
        self._tools_drag_x = 0
        self._tools_drag_y = 0
        self.tools_win.bind("<ButtonPress-1>", self._start_tools_drag)
        self.tools_win.bind("<B1-Motion>", self._on_tools_drag)

        # Apply macOS All-Spaces level
        self._apply_macos_spaces(self.root)
        self._apply_macos_spaces(self.tools_win)

        # State tracking
        self.is_running = True
        self.is_speaking = False
        self.audio_energy = 0.35
        self.anim_phase = 0.0
        self.hud_status = "LISTENING FOR NOTES COMMANDS..."
        self.last_transcript = ""
        self.last_response = ""
        self._is_executing = False

        # Build UI Components
        self._build_red_frame_dock()
        self._build_green_frame_tools()

        # Start animation and synchronization loops
        threading.Thread(target=self._sync_loop, daemon=True).start()
        self._animate()

    def _apply_macos_spaces(self, win):
        """Applies native macOS AppKit floating window configuration."""
        if sys.platform != "darwin":
            return
        try:
            import AppKit
            ns_win = win.winfo_id()
            for window in AppKit.NSApp.windows():
                if window.windowNumber() == ns_win or str(ns_win) in str(window):
                    window.setLevel_(AppKit.NSFloatingWindowLevel)
                    window.setCollectionBehavior_(
                        AppKit.NSWindowCollectionBehaviorCanJoinAllSpaces |
                        AppKit.NSWindowCollectionBehaviorFullScreenAuxiliary
                    )
                    break
        except Exception:
            pass

    def _start_drag(self, event):
        self._drag_x = event.x
        self._drag_y = event.y

    def _on_drag(self, event):
        x = self.root.winfo_x() + (event.x - self._drag_x)
        y = self.root.winfo_y() + (event.y - self._drag_y)
        self.root.geometry(f"+{x}+{y}")

    def _start_tools_drag(self, event):
        self._tools_drag_x = event.x
        self._tools_drag_y = event.y

    def _on_tools_drag(self, event):
        x = self.tools_win.winfo_x() + (event.x - self._tools_drag_x)
        y = self.tools_win.winfo_y() + (event.y - self._tools_drag_y)
        self.tools_win.geometry(f"+{x}+{y}")

    # -------------------------------------------------------------
    # Red Frame: Voice Wave Dock Building
    # -------------------------------------------------------------
    def _build_red_frame_dock(self):
        # Canvas for holographic voice wave
        self.canvas = tk.Canvas(
            self.root,
            width=self.dock_w,
            height=66,
            bg="#050811",
            highlightthickness=1,
            highlightbackground="#FF1744"  # Red Frame aesthetic border
        )
        self.canvas.pack(fill=tk.BOTH, expand=True)

        # Quick command entry and control buttons
        self.cmd_frame = tk.Frame(self.root, bg="#0A0E1A", height=32)
        self.cmd_frame.pack(fill=tk.X, side=tk.BOTTOM, padx=2, pady=2)

        self.mic_badge = tk.Label(
            self.cmd_frame,
            text="🎙 REC",
            bg="#FF1744",
            fg="#FFFFFF",
            font=("Menlo", 9, "bold"),
            padx=6,
            pady=2
        )
        self.mic_badge.pack(side=tk.LEFT, padx=3)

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
        self.cmd_entry.insert(0, "Say or type: 'Create note titled Meeting with discussion points'...")
        self.cmd_entry.bind("<FocusIn>", lambda e: self.cmd_entry.delete(0, tk.END) if "Say or type" in self.cmd_entry.get() else None)
        self.cmd_entry.bind("<Return>", lambda e: self.send_command(self.cmd_entry.get()))

        # Quick action buttons
        btn_quick_note = tk.Button(
            self.cmd_frame,
            text="📝 NEW NOTE",
            bg="#003344",
            fg="#00E5FF",
            font=("Menlo", 8, "bold"),
            relief=tk.FLAT,
            command=lambda: self.send_command("new note")
        )
        btn_quick_note.pack(side=tk.LEFT, padx=2)

        btn_read = tk.Button(
            self.cmd_frame,
            text="🔊 READ NOTE",
            bg="#332200",
            fg="#FFB300",
            font=("Menlo", 8, "bold"),
            relief=tk.FLAT,
            command=lambda: self.send_command("read my latest note")
        )
        btn_read.pack(side=tk.LEFT, padx=2)

    # -------------------------------------------------------------
    # Green Frame: Tools Discovery & Natural Commands Panel Building
    # -------------------------------------------------------------
    def _build_green_frame_tools(self):
        # Header banner with cybernetic green styling
        header_frame = tk.Frame(self.tools_win, bg="#00E676", height=28)
        header_frame.pack(fill=tk.X)

        title_lbl = tk.Label(
            header_frame,
            text="🟢 NOTES SCREEN TOOLS & DISCOVERY",
            bg="#00E676",
            fg="#050811",
            font=("Menlo", 10, "bold"),
            pady=4
        )
        title_lbl.pack(side=tk.LEFT, padx=8)

        # Close/Minimize button
        close_btn = tk.Button(
            header_frame,
            text="✕",
            bg="#00E676",
            fg="#050811",
            font=("Menlo", 9, "bold"),
            relief=tk.FLAT,
            command=self.root.destroy
        )
        close_btn.pack(side=tk.RIGHT, padx=6)

        # Discovered Tools Section
        sec1_lbl = tk.Label(
            self.tools_win,
            text="DISCOVERED WINDOW TOOLS:",
            bg="#060B18",
            fg="#00E676",
            font=("Menlo", 9, "bold"),
            anchor="w"
        )
        sec1_lbl.pack(fill=tk.X, padx=10, pady=(8, 4))

        tools_grid = tk.Frame(self.tools_win, bg="#060B18")
        tools_grid.pack(fill=tk.X, padx=8)

        tools_data = [
            ("📝 New Note", "create note titled New Idea with Project vision and goals"),
            ("🔘 Checklist", "add checklist to note: Design, Build, Test, Deploy"),
            ("📊 Table", "insert a table into note"),
            ("🔤 Format (Aa)", "write note: Heading format"),
            ("🔍 Search", "search notes for access key"),
            ("📁 Folders", "show all notes")
        ]

        for idx, (label, cmd) in enumerate(tools_data):
            row = idx // 2
            col = idx % 2
            btn = tk.Button(
                tools_grid,
                text=label,
                bg="#0B162C",
                fg="#00E5FF",
                activebackground="#00E676",
                activeforeground="#050811",
                font=("Menlo", 8),
                relief=tk.FLAT,
                width=18,
                pady=3,
                command=lambda c=cmd: self.send_command(c)
            )
            btn.grid(row=row, column=col, padx=3, pady=2, sticky="ew")

        # Natural Commands Section
        sec2_lbl = tk.Label(
            self.tools_win,
            text="NATURAL VOICE COMMANDS (CLICK TO RUN):",
            bg="#060B18",
            fg="#FFD600",
            font=("Menlo", 9, "bold"),
            anchor="w"
        )
        sec2_lbl.pack(fill=tk.X, padx=10, pady=(10, 4))

        cmds_frame = tk.Frame(self.tools_win, bg="#060B18")
        cmds_frame.pack(fill=tk.BOTH, expand=True, padx=8, pady=2)

        commands_list = [
            '📝 "Create note titled Meeting Notes with Project updates"',
            '🔘 "Add checklist: Review code, Test build, Merge PR"',
            '✍️ "Write note: Buy groceries and call plumber"',
            '🔍 "Search notes for access key"',
            '🔊 "Read my latest note"',
            '📋 "List all notes in iCloud"'
        ]

        for cmd_text in commands_list:
            raw_cmd = cmd_text.split('"')[1]
            btn_cmd = tk.Button(
                cmds_frame,
                text=cmd_text,
                bg="#081020",
                fg="#E0E6ED",
                activebackground="#00E676",
                activeforeground="#050811",
                font=("Menlo", 8),
                anchor="w",
                relief=tk.FLAT,
                pady=3,
                command=lambda c=raw_cmd: self.send_command(c)
            )
            btn_cmd.pack(fill=tk.X, pady=2)

    # -------------------------------------------------------------
    # Command Dispatch, Speech-to-Text & Text-to-Speech
    # -------------------------------------------------------------
    def send_command(self, command_text: str):
        if self._is_executing or not command_text:
            return
        self._is_executing = True
        self.last_transcript = command_text
        self.hud_status = f"EXECUTING: {command_text[:40]}..."
        self.audio_energy = 0.90

        def _worker():
            try:
                url = f"{self.API_BASE}/command"
                payload = json.dumps({"command": command_text, "speak_audio": True}).encode("utf-8")
                req = urllib.request.Request(url, data=payload, headers={"Content-Type": "application/json"})
                with urllib.request.urlopen(req, timeout=12) as resp:
                    data = json.loads(resp.read().decode("utf-8"))
                    reply = data.get("response", "Task completed.")
                    self.last_response = reply
                    self.hud_status = f"ALONE: {reply[:45]}"
                    # Text-To-Speech output
                    self.speak_text(reply)
            except Exception as e:
                self.hud_status = f"ERROR: {str(e)[:30]}"
            finally:
                self._is_executing = False
                self.audio_energy = 0.35

        threading.Thread(target=_worker, daemon=True).start()

    def speak_text(self, text: str):
        """Native macOS text-to-speech output."""
        clean = text.replace('"', '\\"').replace("'", "")
        if sys.platform == "darwin" and clean:
            try:
                subprocess.Popen(["say", clean[:200]], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
            except Exception:
                pass

    def _sync_loop(self):
        """Polls ALONE voice status and energy."""
        while self.is_running:
            try:
                url_voice = f"{self.API_BASE}/voice/status"
                req = urllib.request.Request(url_voice)
                with urllib.request.urlopen(req, timeout=1.5) as resp:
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

    # -------------------------------------------------------------
    # Voice Wave Holographic Animation
    # -------------------------------------------------------------
    def _animate(self):
        if not self.is_running:
            return
        try:
            if not self.root.winfo_exists():
                return
            self.anim_phase += 0.15
            self.canvas.delete("all")
        except Exception:
            return

        w = self.dock_w
        h = 66
        mid_y = h / 2.0

        # Outer cybernetic border (Red Frame Accent)
        self.canvas.create_rectangle(
            2, 2, w - 2, h - 2,
            outline="#FF1744", width=1.5
        )

        # Header status text
        self.canvas.create_text(
            12, 10,
            text=f"ALONE // APPLE NOTES AGENT  •  {self.hud_status}",
            anchor="w",
            fill="#FF5252",
            font=("Menlo", 9, "bold")
        )

        # Draw holographic multi-frequency sine voice wave
        points = []
        amp = 20.0 * self.audio_energy
        steps = 100
        for i in range(steps + 1):
            x = 20 + (w - 40) * (i / steps)
            t = (i / steps) * 4.0 * math.pi + self.anim_phase
            y = mid_y + 4 + math.sin(t) * amp * math.sin(i / steps * math.pi)
            points.extend([x, y])

        if len(points) >= 4:
            # Glow shadow wave
            self.canvas.create_line(points, fill="#FF1744", width=3, smooth=True)
            # Core bright wave
            self.canvas.create_line(points, fill="#FFFFFF", width=1.5, smooth=True)

        # Secondary counter-wave
        sub_points = []
        sub_amp = amp * 0.55
        for i in range(steps + 1):
            x = 20 + (w - 40) * (i / steps)
            t = (i / steps) * 3.0 * math.pi - self.anim_phase * 0.8
            y = mid_y + 4 + math.sin(t) * sub_amp * math.sin(i / steps * math.pi)
            sub_points.extend([x, y])

        if len(sub_points) >= 4:
            self.canvas.create_line(sub_points, fill="#00E5FF", width=1.2, smooth=True)

        # STT Live Transcript / Feedback text
        transcript_display = self.last_transcript or "Speak or select a command from the Green Tools panel..."
        self.canvas.create_text(
            12, h - 10,
            text=f"STT: {transcript_display[:65]}",
            anchor="w",
            fill="#00E5FF",
            font=("Menlo", 8)
        )

        self.root.after(35, self._animate)

    def run(self):
        try:
            self.root.mainloop()
        except KeyboardInterrupt:
            self.is_running = False


if __name__ == "__main__":
    hud = NotesAgentHUD()
    hud.run()
