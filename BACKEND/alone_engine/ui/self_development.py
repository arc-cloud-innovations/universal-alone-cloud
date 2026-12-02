"""ALONE Self-Development Studio View.

Provides an interactive visual dashboard for autonomous self-development,
real-time step progression stepper, progress bar, report viewer, and rollback controls.
"""

import tkinter as tk
from tkinter import ttk
from typing import Callable, Optional, Dict, Any
from ui.theme import Theme, FONT_TITLE, FONT_SUBTITLE, FONT_BODY, FONT_BODY_BOLD, FONT_SMALL, FONT_CODE


class SelfDevelopmentView(tk.Frame):
    """Visual interface for ALONE's self-development and self-update engine."""

    STEPS = [
        "Project located",
        "Architecture analyzed",
        "Change plan created",
        "Checkpoint created",
        "Modifying files",
        "Running tests",
        "Verification & Activation"
    ]

    def __init__(
        self,
        master: tk.Widget,
        on_inspect_code: Callable[[], str],
        on_execute_update: Callable[[str], Dict[str, Any]],
        on_rollback: Callable[[], str]
    ):
        super().__init__(master, bg=Theme.BG_MAIN)
        self.on_inspect_code = on_inspect_code
        self.on_execute_update = on_execute_update
        self.on_rollback = on_rollback

        self._build_header()
        self._build_input_controls()
        self._build_stepper_and_progress()
        self._build_report_console()

    def _build_header(self):
        header_frame = tk.Frame(self, bg=Theme.BG_MAIN, pady=10)
        header_frame.pack(fill=tk.X, padx=20)

        title_lbl = tk.Label(header_frame, text="🔧 Self-Development Studio", font=FONT_TITLE, fg=Theme.CYAN, bg=Theme.BG_MAIN)
        title_lbl.pack(side=tk.LEFT)

        rollback_btn = tk.Button(
            header_frame, text="↺ Rollback Latest", bg=Theme.BG_CARD, fg=Theme.CORAL,
            relief="flat", font=FONT_SMALL, padx=8, pady=4, cursor="pointinghand",
            command=self._handle_rollback
        )
        rollback_btn.pack(side=tk.RIGHT)

        inspect_btn = tk.Button(
            header_frame, text="🔍 Inspect Code", bg=Theme.BG_CARD, fg=Theme.TEXT_PRIMARY,
            relief="flat", font=FONT_SMALL, padx=8, pady=4, cursor="pointinghand",
            command=self._handle_inspect
        )
        inspect_btn.pack(side=tk.RIGHT, padx=6)

    def _build_input_controls(self):
        box_frame = tk.Frame(self, bg=Theme.BG_CARD, bd=1, relief="solid", highlightbackground=Theme.BORDER, padx=14, pady=10)
        box_frame.pack(fill=tk.X, padx=20, pady=5)

        lbl = tk.Label(box_frame, text="REQUEST CODE MODIFICATION / SELF-UPDATE", font=FONT_SMALL, fg=Theme.TEXT_SECONDARY, bg=Theme.BG_CARD)
        lbl.pack(anchor="w")

        input_row = tk.Frame(box_frame, bg=Theme.BG_CARD, pady=4)
        input_row.pack(fill=tk.X)

        entry_border = tk.Frame(input_row, bg=Theme.BG_INPUT, bd=1, relief="solid", highlightbackground=Theme.BORDER)
        entry_border.pack(side=tk.LEFT, fill=tk.X, expand=True, ipady=3, padx=(0, 8))

        self.update_entry = tk.Entry(
            entry_border, bg=Theme.BG_INPUT, fg=Theme.TEXT_PRIMARY,
            insertbackground=Theme.CYAN, font=FONT_BODY, relief="flat", highlightthickness=0
        )
        self.update_entry.pack(fill=tk.X, expand=True, padx=8, pady=2)
        self.update_entry.insert(0, "ALONE, add a test command")
        self.update_entry.bind("<Return>", lambda e: self._handle_run_update())

        run_btn = tk.Button(
            input_row, text="Execute Self-Update", bg=Theme.CYAN, fg="#000000",
            relief="flat", font=FONT_BODY_BOLD, padx=12, pady=4, cursor="pointinghand",
            command=self._handle_run_update
        )
        run_btn.pack(side=tk.RIGHT)

    def _build_stepper_and_progress(self):
        stepper_frame = tk.Frame(self, bg=Theme.BG_CARD, bd=1, relief="solid", highlightbackground=Theme.BORDER, padx=14, pady=10)
        stepper_frame.pack(fill=tk.X, padx=20, pady=5)

        step_title = tk.Label(stepper_frame, text="UPDATE PIPELINE PROGRESS", font=FONT_SMALL, fg=Theme.TEXT_SECONDARY, bg=Theme.BG_CARD)
        step_title.pack(anchor="w", pady=(0, 6))

        self.step_labels = []
        for step_name in self.STEPS:
            lbl = tk.Label(
                stepper_frame, text=f"○  {step_name}", font=FONT_BODY,
                fg=Theme.TEXT_MUTED, bg=Theme.BG_CARD, anchor="w"
            )
            lbl.pack(fill=tk.X, pady=1)
            self.step_labels.append(lbl)

        # Progress bar
        pbar_row = tk.Frame(stepper_frame, bg=Theme.BG_CARD, pady=6)
        pbar_row.pack(fill=tk.X)

        self.progress_bar = ttk.Progressbar(pbar_row, orient="horizontal", mode="determinate", length=400)
        self.progress_bar.pack(side=tk.LEFT, fill=tk.X, expand=True, padx=(0, 10))
        self.progress_bar["value"] = 0

        self.progress_lbl = tk.Label(pbar_row, text="0%", font=FONT_BODY_BOLD, fg=Theme.CYAN, bg=Theme.BG_CARD)
        self.progress_lbl.pack(side=tk.RIGHT)

    def _build_report_console(self):
        console_frame = tk.Frame(self, bg=Theme.BG_CARD, bd=1, relief="solid", highlightbackground=Theme.BORDER, padx=14, pady=8)
        console_frame.pack(fill=tk.BOTH, expand=True, padx=20, pady=5)

        lbl = tk.Label(console_frame, text="VERIFICATION & EXECUTION REPORT", font=FONT_SMALL, fg=Theme.TEXT_SECONDARY, bg=Theme.BG_CARD)
        lbl.pack(anchor="w")

        self.report_text = tk.Text(
            console_frame, bg=Theme.BG_INPUT, fg=Theme.TEXT_PRIMARY,
            font=FONT_CODE, relief="flat", highlightthickness=0, bd=0, height=6
        )
        self.report_text.pack(fill=tk.BOTH, expand=True, pady=(4, 0))
        self.report_text.insert(tk.END, "ALONE Self-Development engine ready.\nEnter a modification request above to begin.")
        self.report_text.config(state=tk.DISABLED)

    def _set_step_state(self, step_idx: int, status: str):
        """Updates the visual stepper row (done: ✓, active: ●, pending: ○)."""
        if 0 <= step_idx < len(self.step_labels):
            name = self.STEPS[step_idx]
            lbl = self.step_labels[step_idx]
            if status == "done":
                lbl.config(text=f"✓  {name}", fg=Theme.GREEN)
            elif status == "active":
                lbl.config(text=f"●  {name}", fg=Theme.AMBER)
            else:
                lbl.config(text=f"○  {name}", fg=Theme.TEXT_MUTED)

    def _set_progress(self, percent: int):
        self.progress_bar["value"] = percent
        self.progress_lbl.config(text=f"{percent}%")
        self.update_idletasks()

    def _handle_inspect(self):
        report = self.on_inspect_code()
        self._write_report(report)

    def _handle_rollback(self):
        res = self.on_rollback()
        self._write_report(res)

    def _handle_run_update(self):
        cmd = self.update_entry.get().strip()
        if not cmd:
            return

        # Reset stepper
        for i in range(len(self.STEPS)):
            self._set_step_state(i, "pending")
        self._set_progress(10)

        # Animate step progression
        self._set_step_state(0, "done")
        self._set_step_state(1, "done")
        self._set_step_state(2, "done")
        self._set_progress(45)

        self._set_step_state(3, "done")
        self._set_step_state(4, "active")
        self._set_progress(70)

        self.update_idletasks()

        # Run actual execution
        res = self.on_execute_update(cmd)
        
        self._set_step_state(4, "done")
        self._set_step_state(5, "done")
        self._set_step_state(6, "done" if res.get("success") else "active")
        self._set_progress(100)

        report_content = res.get("report", str(res))
        self._write_report(report_content)

    def _write_report(self, text: str):
        self.report_text.config(state=tk.NORMAL)
        self.report_text.delete("1.0", tk.END)
        self.report_text.insert(tk.END, text)
        self.report_text.config(state=tk.DISABLED)
