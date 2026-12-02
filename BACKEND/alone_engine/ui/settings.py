"""ALONE Settings Management View.

Configures voice preferences, AI provider selections, floating orb toggles,
and self-development security policies.
"""

import tkinter as tk
from tkinter import ttk
from typing import Dict, Any, Callable, Optional
from ui.theme import Theme, FONT_TITLE, FONT_SUBTITLE, FONT_BODY, FONT_BODY_BOLD, FONT_SMALL


class SettingsView(tk.Frame):
    """Configuration interface for ALONE voice, AI, and system preferences."""

    def __init__(self, master: tk.Widget, settings_dict: Dict[str, Any], on_save: Optional[Callable[[Dict[str, Any]], None]] = None):
        super().__init__(master, bg=Theme.BG_MAIN)
        self.settings_dict = settings_dict
        self.on_save = on_save

        self._build_header()
        self._build_settings_form()

    def _build_header(self):
        header_frame = tk.Frame(self, bg=Theme.BG_MAIN, pady=10)
        header_frame.pack(fill=tk.X, padx=20)

        title_lbl = tk.Label(header_frame, text="Preferences & Settings", font=FONT_TITLE, fg=Theme.TEXT_PRIMARY, bg=Theme.BG_MAIN)
        title_lbl.pack(side=tk.LEFT)

        save_btn = tk.Button(
            header_frame, text="Save Settings", bg=Theme.CYAN, fg="#000000",
            relief="flat", font=FONT_BODY_BOLD, padx=12, pady=4, cursor="pointinghand",
            command=self._handle_save
        )
        save_btn.pack(side=tk.RIGHT)

    def _build_settings_form(self):
        form_frame = tk.Frame(self, bg=Theme.BG_MAIN)
        form_frame.pack(fill=tk.BOTH, expand=True, padx=20, pady=5)

        # 1. Voice Section
        self._create_section(form_frame, "VOICE & WAKE WORD")
        self.entry_wake = self._create_field(form_frame, "Wake Phrase:", self.settings_dict.get("wake_phrase", "Hey ALONE"))
        self.entry_sleep = self._create_field(form_frame, "Sleep Phrase:", self.settings_dict.get("sleep_phrase", "ALONE, go to sleep"))
        self.combo_tts = self._create_combo(form_frame, "TTS Provider:", ["system (macOS say)", "mock"], "system (macOS say)")

        # 2. AI Intelligence Section
        self._create_section(form_frame, "AI INTELLIGENCE & REASONING")
        self.combo_ai = self._create_combo(form_frame, "AI Provider:", ["local (Deterministic/Rules)", "openai", "gemini", "anthropic"], "local (Deterministic/Rules)")
        self.entry_model = self._create_field(form_frame, "Model Name:", self.settings_dict.get("ai_model", "local-rules-v1"))

        # 3. System & UI Section
        self._create_section(form_frame, "SYSTEM & FLOATING OVERLAY")
        self.var_floating = tk.BooleanVar(value=True)
        chk_orb = tk.Checkbutton(
            form_frame, text="Enable Always-On-Top Floating Orb Overlay",
            variable=self.var_floating, font=FONT_BODY, fg=Theme.TEXT_PRIMARY,
            bg=Theme.BG_MAIN, selectcolor=Theme.BG_CARD, activebackground=Theme.BG_MAIN,
            activeforeground=Theme.CYAN
        )
        chk_orb.pack(anchor="w", pady=4)

        self.var_autostart = tk.BooleanVar(value=True)
        chk_auto = tk.Checkbutton(
            form_frame, text="Start ALONE Background Agent at Device Login",
            variable=self.var_autostart, font=FONT_BODY, fg=Theme.TEXT_PRIMARY,
            bg=Theme.BG_MAIN, selectcolor=Theme.BG_CARD, activebackground=Theme.BG_MAIN,
            activeforeground=Theme.CYAN
        )
        chk_auto.pack(anchor="w", pady=4)

    def _create_section(self, parent: tk.Widget, title: str):
        sec_lbl = tk.Label(parent, text=title, font=FONT_SMALL, fg=Theme.TEXT_SECONDARY, bg=Theme.BG_MAIN)
        sec_lbl.pack(anchor="w", pady=(10, 4))
        divider = tk.Frame(parent, height=1, bg=Theme.BORDER)
        divider.pack(fill=tk.X, pady=(0, 6))

    def _create_field(self, parent: tk.Widget, label_text: str, default_val: str) -> tk.Entry:
        row = tk.Frame(parent, bg=Theme.BG_MAIN, pady=2)
        row.pack(fill=tk.X)

        lbl = tk.Label(row, text=label_text, width=16, anchor="w", font=FONT_BODY, fg=Theme.TEXT_PRIMARY, bg=Theme.BG_MAIN)
        lbl.pack(side=tk.LEFT)

        border = tk.Frame(row, bg=Theme.BG_INPUT, bd=1, relief="solid", highlightbackground=Theme.BORDER)
        border.pack(side=tk.LEFT, fill=tk.X, expand=True, ipady=2)

        entry = tk.Entry(border, bg=Theme.BG_INPUT, fg=Theme.TEXT_PRIMARY, insertbackground=Theme.CYAN, font=FONT_BODY, relief="flat")
        entry.pack(fill=tk.X, expand=True, padx=6)
        entry.insert(0, str(default_val))
        return entry

    def _create_combo(self, parent: tk.Widget, label_text: str, values: list, default_val: str) -> ttk.Combobox:
        row = tk.Frame(parent, bg=Theme.BG_MAIN, pady=2)
        row.pack(fill=tk.X)

        lbl = tk.Label(row, text=label_text, width=16, anchor="w", font=FONT_BODY, fg=Theme.TEXT_PRIMARY, bg=Theme.BG_MAIN)
        lbl.pack(side=tk.LEFT)

        combo = ttk.Combobox(row, values=values, state="readonly", font=FONT_BODY)
        combo.pack(side=tk.LEFT, fill=tk.X, expand=True)
        combo.set(default_val)
        return combo

    def _handle_save(self):
        new_settings = {
            "wake_phrase": self.entry_wake.get().strip(),
            "sleep_phrase": self.entry_sleep.get().strip(),
            "ai_provider": self.combo_ai.get(),
            "ai_model": self.entry_model.get().strip(),
            "floating_orb": self.var_floating.get(),
            "autostart": self.var_autostart.get(),
        }
        if self.on_save:
            self.on_save(new_settings)
