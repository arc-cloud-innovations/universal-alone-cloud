"""ALONE Conversation View.

Displays interactive chat messages, glowing assistant orb header,
quick command chips, and voice/text inputs.
"""

import tkinter as tk
from tkinter import ttk
from typing import Callable, Optional
from ui.theme import Theme, FONT_HERO, FONT_SUBTITLE, FONT_BODY, FONT_BODY_BOLD, FONT_SMALL, FONT_CODE


class ConversationView(tk.Frame):
    """Modern conversation interface for talking to ALONE."""

    def __init__(
        self,
        master: tk.Widget,
        on_send_command: Callable[[str], None],
        on_mic_toggle: Optional[Callable[[], None]] = None
    ):
        super().__init__(master, bg=Theme.BG_MAIN)
        self.on_send_command = on_send_command
        self.on_mic_toggle = on_mic_toggle

        self._build_header()
        self._build_chat_stream()
        self._build_quick_chips()
        self._build_input_bar()

    def _build_header(self):
        """Header banner with glowing assistant title."""
        header_frame = tk.Frame(self, bg=Theme.BG_MAIN, pady=12)
        header_frame.pack(fill=tk.X, padx=20)

        title_lbl = tk.Label(
            header_frame,
            text="◉ ALONE",
            font=FONT_HERO,
            fg=Theme.CYAN,
            bg=Theme.BG_MAIN
        )
        title_lbl.pack(anchor="w")

        subtitle_lbl = tk.Label(
            header_frame,
            text='"How can I help you today?"',
            font=FONT_SUBTITLE,
            fg=Theme.TEXT_SECONDARY,
            bg=Theme.BG_MAIN
        )
        subtitle_lbl.pack(anchor="w", pady=(2, 0))

    def _build_chat_stream(self):
        """Scrollable conversation transcript."""
        chat_container = tk.Frame(self, bg=Theme.BG_CARD, bd=1, relief="solid", highlightbackground=Theme.BORDER)
        chat_container.pack(fill=tk.BOTH, expand=True, padx=20, pady=5)

        self.chat_canvas = tk.Canvas(chat_container, bg=Theme.BG_CARD, highlightthickness=0)
        self.scrollbar = ttk.Scrollbar(chat_container, orient="vertical", command=self.chat_canvas.yview)
        
        self.scrollable_frame = tk.Frame(self.chat_canvas, bg=Theme.BG_CARD)
        self.scrollable_frame.bind(
            "<Configure>",
            lambda e: self.chat_canvas.configure(scrollregion=self.chat_canvas.bbox("all"))
        )

        self.canvas_window = self.chat_canvas.create_window((0, 0), window=self.scrollable_frame, anchor="nw")
        self.chat_canvas.bind("<Configure>", lambda e: self.chat_canvas.itemconfig(self.canvas_window, width=e.width))
        self.chat_canvas.configure(yscrollcommand=self.scrollbar.set)

        self.chat_canvas.pack(side=tk.LEFT, fill=tk.BOTH, expand=True, padx=8, pady=8)
        self.scrollbar.pack(side=tk.RIGHT, fill=tk.Y)

    def _build_quick_chips(self):
        """Quick action buttons for popular commands."""
        chips_frame = tk.Frame(self, bg=Theme.BG_MAIN, pady=6)
        chips_frame.pack(fill=tk.X, padx=20)

        quick_cmds = [
            ("Check System", "Check my system"),
            ("Check RAM", "Check my RAM"),
            ("Storage", "Check my storage"),
            ("Running Apps", "What applications are running?"),
            ("Health", "ALONE, check your health"),
            ("Inspect Code", "ALONE, inspect your command system"),
        ]

        for label, cmd in quick_cmds:
            btn = tk.Button(
                chips_frame,
                text=label,
                bg=Theme.BG_CARD,
                fg=Theme.TEXT_PRIMARY,
                activebackground=Theme.BG_CARD_HOVER,
                activeforeground=Theme.CYAN,
                relief="flat",
                font=FONT_SMALL,
                padx=8,
                pady=4,
                cursor="pointinghand",
                command=lambda c=cmd: self.on_send_command(c)
            )
            btn.pack(side=tk.LEFT, padx=3)

    def _build_input_bar(self):
        """Text prompt box and Talk button."""
        input_container = tk.Frame(self, bg=Theme.BG_MAIN, pady=10)
        input_container.pack(fill=tk.X, padx=20)

        input_box_frame = tk.Frame(input_container, bg=Theme.BG_INPUT, bd=1, relief="solid", highlightbackground=Theme.BORDER)
        input_box_frame.pack(side=tk.LEFT, fill=tk.X, expand=True, ipady=4, padx=(0, 8))

        self.input_entry = tk.Entry(
            input_box_frame,
            bg=Theme.BG_INPUT,
            fg=Theme.TEXT_PRIMARY,
            insertbackground=Theme.CYAN,
            font=FONT_BODY,
            relief="flat",
            highlightthickness=0
        )
        self.input_entry.pack(fill=tk.X, expand=True, padx=10, pady=4)
        self.input_entry.bind("<Return>", self._handle_submit)

        # Send Button
        send_btn = tk.Button(
            input_container,
            text="Send",
            bg=Theme.CYAN,
            fg="#000000",
            activebackground="#00B4D8",
            activeforeground="#000000",
            relief="flat",
            font=FONT_BODY_BOLD,
            padx=14,
            pady=4,
            cursor="pointinghand",
            command=self._handle_submit
        )
        send_btn.pack(side=tk.LEFT, padx=4)

        # Voice Mic Button
        self.mic_btn = tk.Button(
            input_container,
            text="🎙 Voice",
            bg=Theme.BG_CARD,
            fg=Theme.GREEN,
            activebackground=Theme.BG_CARD_HOVER,
            activeforeground=Theme.GREEN,
            relief="flat",
            font=FONT_BODY_BOLD,
            padx=12,
            pady=4,
            cursor="pointinghand",
            command=self.on_mic_toggle or (lambda: None)
        )
        self.mic_btn.pack(side=tk.LEFT)

    def _handle_submit(self, event=None):
        text = self.input_entry.get().strip()
        if text:
            self.input_entry.delete(0, tk.END)
            self.on_send_command(text)

    def append_message(self, role: str, content: str, tool_used: Optional[str] = None):
        """Appends a speech bubble message to the conversation stream."""
        is_user = (role.lower() == "user")
        
        msg_frame = tk.Frame(self.scrollable_frame, bg=Theme.BG_CARD, pady=4)
        msg_frame.pack(fill=tk.X, expand=True, padx=4)

        bubble_bg = Theme.BG_CARD_HOVER if is_user else Theme.BG_MAIN
        accent_color = Theme.TEXT_PRIMARY if is_user else Theme.CYAN
        role_label = "You" if is_user else "ALONE"

        bubble = tk.Frame(msg_frame, bg=bubble_bg, bd=1, relief="solid", highlightbackground=Theme.BORDER, padx=12, pady=8)
        bubble.pack(side=tk.RIGHT if is_user else tk.LEFT, fill=tk.X, expand=False)

        header_lbl = tk.Label(
            bubble,
            text=f"● {role_label}" if not is_user else role_label,
            font=FONT_SMALL,
            fg=accent_color,
            bg=bubble_bg
        )
        header_lbl.pack(anchor="w")

        content_lbl = tk.Label(
            bubble,
            text=content,
            font=FONT_BODY,
            fg=Theme.TEXT_PRIMARY,
            bg=bubble_bg,
            justify=tk.LEFT,
            wraplength=480
        )
        content_lbl.pack(anchor="w", pady=(2, 0))

        if tool_used:
            tool_badge = tk.Label(
                bubble,
                text=f"⚙ {tool_used}",
                font=FONT_SMALL,
                fg=Theme.TEXT_MUTED,
                bg=bubble_bg
            )
            tool_badge.pack(anchor="w", pady=(2, 0))

        # Auto-scroll to bottom
        self.update_idletasks()
        self.chat_canvas.yview_moveto(1.0)
