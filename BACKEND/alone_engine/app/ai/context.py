from typing import List, Dict, Any, Optional
from app.system.system_context import SystemContext


class AIContext:
    """Assembles prompt context including opened window screen info, system telemetry, short-term history, and tools."""

    @staticmethod
    def get_opened_window_summary() -> str:
        """Inspects the currently active opened window screen on macOS."""
        try:
            from app.agents.macos.applications import MacOSApplicationController
            front_app = MacOSApplicationController.get_frontmost_app() or "Finder"
            
            is_browser = any(b in front_app.lower() for b in ["chrome", "safari", "edge", "arc", "brave"])
            window_details = f"Active Opened Window: '{front_app}'"
            
            if is_browser:
                try:
                    import subprocess
                    script = f'''
                    tell application "{front_app}"
                        if (count of windows) > 0 then
                            return (title of active tab of front window) & "|||" & (URL of active tab of front window)
                        end if
                    end tell
                    '''
                    res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=2)
                    if res.returncode == 0 and "|||" in res.stdout:
                        title, url = res.stdout.strip().split("|||", 1)
                        window_details += f"\n  Page Title: '{title}'\n  Page URL: {url}"
                except Exception:
                    pass
            return window_details
        except Exception:
            return "Active Opened Window: Finder"

    @staticmethod
    def build_context(
        system_context: SystemContext,
        conversation_history: List[Dict[str, Any]],
        tools_summary: str,
        active_window_info: Optional[str] = None
    ) -> str:
        history_lines = []
        for msg in conversation_history[-6:]:
            history_lines.append(f"{msg.get('role', 'user')}: {msg.get('content', '')}")
        history_str = "\n".join(history_lines) if history_lines else "No previous conversation in this session."

        opened_win = active_window_info or AIContext.get_opened_window_summary()

        return (
            f"Host Platform: {system_context.os.name} {system_context.os.version} ({system_context.device.model})\n"
            f"[OPENED WINDOW SCREEN]\n{opened_win}\n\n"
            f"Primary IP: {system_context.network.primary_ip or 'Local'}\n"
            f"CPU Usage: {system_context.cpu.usage_percent:.1f}%\n"
            f"Memory Usage: {system_context.memory.usage_percent:.1f}%\n"
            f"Available Tools: {tools_summary}\n\n"
            f"Recent Conversation:\n{history_str}"
        )
