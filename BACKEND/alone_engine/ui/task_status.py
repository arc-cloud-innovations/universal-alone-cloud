"""ALONE System & Task Status View.

Displays live hardware telemetry (CPU, RAM, Storage, Battery),
running applications, and recent task execution logs.
"""

import tkinter as tk
from tkinter import ttk
from typing import List, Dict, Any, Optional
from ui.theme import Theme, FONT_TITLE, FONT_SUBTITLE, FONT_BODY, FONT_BODY_BOLD, FONT_SMALL, FONT_CODE


class TaskStatusView(tk.Frame):
    """Visual hardware status, running apps, and task execution history."""

    def __init__(self, master: tk.Widget, get_system_context_fn, get_recent_tasks_fn):
        super().__init__(master, bg=Theme.BG_MAIN)
        self.get_system_context_fn = get_system_context_fn
        self.get_recent_tasks_fn = get_recent_tasks_fn

        self._build_header()
        self._build_telemetry_cards()
        self._build_apps_and_tasks_section()
        self.refresh()

    def _build_header(self):
        header_frame = tk.Frame(self, bg=Theme.BG_MAIN, pady=10)
        header_frame.pack(fill=tk.X, padx=20)

        title_lbl = tk.Label(header_frame, text="System Awareness & Tasks", font=FONT_TITLE, fg=Theme.TEXT_PRIMARY, bg=Theme.BG_MAIN)
        title_lbl.pack(side=tk.LEFT)

        refresh_btn = tk.Button(
            header_frame, text="↻ Refresh", bg=Theme.BG_CARD, fg=Theme.CYAN,
            relief="flat", font=FONT_SMALL, padx=8, pady=4, cursor="pointinghand",
            command=self.refresh
        )
        refresh_btn.pack(side=tk.RIGHT)

    def _build_telemetry_cards(self):
        """Four diagnostic gauge cards: CPU, RAM, Storage, Battery."""
        cards_container = tk.Frame(self, bg=Theme.BG_MAIN, pady=5)
        cards_container.pack(fill=tk.X, padx=20)

        self.card_cpu = self._create_card(cards_container, "CPU", "0.0%", Theme.CYAN)
        self.card_ram = self._create_card(cards_container, "RAM", "0.0%", Theme.VIOLET)
        self.card_storage = self._create_card(cards_container, "Storage", "0.0%", Theme.BLUE)
        self.card_battery = self._create_card(cards_container, "Battery", "100%", Theme.GREEN)

        for i, card in enumerate([self.card_cpu, self.card_ram, self.card_storage, self.card_battery]):
            card.pack(side=tk.LEFT, fill=tk.BOTH, expand=True, padx=4 if i > 0 else 0)

    def _create_card(self, parent: tk.Widget, title: str, initial_val: str, accent: str) -> tk.Frame:
        card = tk.Frame(parent, bg=Theme.BG_CARD, bd=1, relief="solid", highlightbackground=Theme.BORDER, padx=12, pady=10)
        
        lbl_title = tk.Label(card, text=title.upper(), font=FONT_SMALL, fg=Theme.TEXT_SECONDARY, bg=Theme.BG_CARD)
        lbl_title.pack(anchor="w")

        lbl_val = tk.Label(card, text=initial_val, font=FONT_TITLE, fg=accent, bg=Theme.BG_CARD)
        lbl_val.pack(anchor="w", pady=(4, 0))

        card.lbl_val = lbl_val
        return card

    def _build_apps_and_tasks_section(self):
        """Split view: Running Applications on Left, Executed Tasks on Right."""
        split_frame = tk.Frame(self, bg=Theme.BG_MAIN, pady=10)
        split_frame.pack(fill=tk.BOTH, expand=True, padx=20)

        # Left Column: Running Apps
        apps_frame = tk.Frame(split_frame, bg=Theme.BG_CARD, bd=1, relief="solid", highlightbackground=Theme.BORDER, padx=12, pady=10)
        apps_frame.pack(side=tk.LEFT, fill=tk.BOTH, expand=True, padx=(0, 6))

        apps_title = tk.Label(apps_frame, text="Active Running Applications", font=FONT_SUBTITLE, fg=Theme.TEXT_PRIMARY, bg=Theme.BG_CARD)
        apps_title.pack(anchor="w", pady=(0, 6))

        self.apps_listbox = tk.Listbox(
            apps_frame, bg=Theme.BG_INPUT, fg=Theme.TEXT_PRIMARY,
            selectbackground=Theme.BG_CARD_HOVER, selectforeground=Theme.CYAN,
            font=FONT_SMALL, relief="flat", highlightthickness=0, bd=0
        )
        self.apps_listbox.pack(fill=tk.BOTH, expand=True)

        # Right Column: Recent Tasks
        tasks_frame = tk.Frame(split_frame, bg=Theme.BG_CARD, bd=1, relief="solid", highlightbackground=Theme.BORDER, padx=12, pady=10)
        tasks_frame.pack(side=tk.RIGHT, fill=tk.BOTH, expand=True, padx=(6, 0))

        tasks_title = tk.Label(tasks_frame, text="Recent Executed Tasks", font=FONT_SUBTITLE, fg=Theme.TEXT_PRIMARY, bg=Theme.BG_CARD)
        tasks_title.pack(anchor="w", pady=(0, 6))

        self.tasks_listbox = tk.Listbox(
            tasks_frame, bg=Theme.BG_INPUT, fg=Theme.TEXT_PRIMARY,
            selectbackground=Theme.BG_CARD_HOVER, selectforeground=Theme.GREEN,
            font=FONT_SMALL, relief="flat", highlightthickness=0, bd=0
        )
        self.tasks_listbox.pack(fill=tk.BOTH, expand=True)

    def refresh(self):
        """Pulls latest telemetry and activity records from Assistant."""
        try:
            ctx = self.get_system_context_fn() if self.get_system_context_fn else None
            if ctx:
                cpu_pct = ctx.cpu.usage_percent if ctx.cpu else 0.0
                ram_pct = ctx.memory.percent if ctx.memory else 0.0
                storage_pct = ctx.storage.percent if ctx.storage else 0.0
                battery_pct = ctx.battery.percent if ctx.battery else 100.0

                self.card_cpu.lbl_val.config(text=f"{cpu_pct:.1f}%")
                self.card_ram.lbl_val.config(text=f"{ram_pct:.1f}%")
                self.card_storage.lbl_val.config(text=f"{storage_pct:.1f}%")
                self.card_battery.lbl_val.config(text=f"{battery_pct:.0f}%")

                # Update running applications
                self.apps_listbox.delete(0, tk.END)
                apps = ctx.running_applications or []
                for app in apps:
                    self.apps_listbox.insert(tk.END, f"  ▶  {app}")
        except Exception:
            pass

        try:
            # Update recent tasks
            self.tasks_listbox.delete(0, tk.END)
            tasks = self.get_recent_tasks_fn() if self.get_recent_tasks_fn else []
            for t in tasks:
                self.tasks_listbox.insert(tk.END, f"  ✓  {t}")
        except Exception:
            pass
