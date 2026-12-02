import re
from typing import Dict, Any, Optional
from pydantic import BaseModel


class IntentResult(BaseModel):
    intent: str
    tool_name: Optional[str] = None
    parameters: Dict[str, Any] = {}
    confidence: float = 1.0


class RuleBasedIntentDetector:
    """High-speed deterministic intent classifier matching standard system voice commands."""

    PATTERNS = [
        (r"\b(check|what is|how much|status of|show)\s+(my\s+)?ram\b", "get_ram", {}),
        (r"\b(ram usage|memory usage|memory status)\b", "get_ram", {}),
        (r"\b(check|show|what is)\s+(my\s+)?(system|os|system info|specs)\b", "get_system_info", {}),
        (r"\b(system info|system specs|os info)\b", "get_system_info", {}),
        (r"\bwhat os am i using\b", "get_system_info", {}),
        (r"\b(check\s+(my\s+)?cpu|cpu usage|check cpu)\b", "get_cpu_usage", {}),
        (r"\b(check\s+(my\s+)?storage|check\s+(my\s+)?disk|storage usage|storage status)\b", "get_storage", {}),
        (r"\b(battery status|check battery|battery percentage)\b", "get_battery_status", {}),
        (r"\b(show|what|list|get)\s+(the\s+)?(running|active)\s+(apps?|applications?)\b", "get_running_apps", {}),
        (r"\bwhat applications are running\b", "get_running_apps", {}),
        # App Store & Active Window Specific Tasks & Bottom Voice Wave HUD
        (r"\b(float|launch|show|open|display)\s+(the\s+)?(floating\s+)?(bottom\s+)?(voice\s+)?wave(\s+hud|\s+bar|\s+dock)?\b", "active_window_task", {"action": "float_hud"}),
        (r"\b(display|show|open)\s+(the\s+)?voice\s+wave\s+(at|on|from)\s+(the\s+)?(bottom|every\s+window|every\s+screen)\b", "active_window_task", {"action": "float_hud"}),
        (r"\b(voice\s+wave\s+on\s+every\s+window|bottom\s+voice\s+wave|bottom\s+voice\s+bar|dock\s+voice\s+wave)\b", "active_window_task", {"action": "float_hud"}),
        (r"\b(search\s+(in|on)\s+app\s*store\s+(for\s+)?(?P<query>.+))\b", "active_window_task", {"action": "search", "app_name": "App Store"}),
        (r"\b(search\s+(for\s+)?(?P<query>.+)\s+(in|on)\s+app\s*store)\b", "active_window_task", {"action": "search", "app_name": "App Store"}),
        (r"\b(open\s+app\s*store\s+(and\s+)?search\s+(for\s+)?(?P<query>.+))\b", "active_window_task", {"action": "search", "app_name": "App Store"}),
        (r"\b(hair|here|please)?\s*(control|use|focus|switch\s+to)\s+(the\s+)?app\s*store\b", "window_control", {"action": "focus", "app_name": "App Store"}),
        (r"\b(open\s+(the\s+)?app\s*store|switch\s+to\s+app\s*store|launch\s+app\s*store)\b", "open_app", {"app_name": "App Store"}),
        (r"\b(scroll\s+down\s+on\s+this\s+screen|scroll\s+down\s+this\s+window|scroll\s+down\s+on\s+screen)\b", "active_window_task", {"action": "scroll_down"}),
        (r"\b(scroll\s+up\s+on\s+this\s+screen|scroll\s+up\s+this\s+window|scroll\s+up\s+on\s+screen)\b", "active_window_task", {"action": "scroll_up"}),
        (r"\b(press\s+enter|hit\s+enter|submit\s+this|press\s+return)\b", "active_window_task", {"action": "submit"}),
        (r"\b(press\s+escape|hit\s+escape|cancel\s+this)\b", "active_window_task", {"action": "escape"}),
        (r"\b(close\s+this\s+window|close\s+current\s+window)\b", "active_window_task", {"action": "close_window"}),
        (r"\b(select\s+all\s+on\s+this\s+screen|select\s+all\s+here)\b", "active_window_task", {"action": "select_all"}),
        (r"\b(type|write)\s+(?P<query>.+)\s+(on\s+this\s+screen|here|in\s+this\s+window)\b", "active_window_task", {"action": "type"}),
        (r"\bsearch\s+(on\s+)?(this\s+)?screen\s+(for\s+)?(?P<query>.+)", "active_window_task", {"action": "search"}),
        (r"\bsearch\s+(in\s+|on\s+)?(?P<app_name>app\s*store|finder|notes|music|terminal|settings)\s+(for\s+)?(?P<query>.+)", "active_window_task", {"action": "search"}),
        (r"\bsearch\s+(for\s+)?(?P<query>.+)\s+(in|on)\s+(?P<app_name>app\s*store|finder|notes|music|terminal|settings)\b", "active_window_task", {"action": "search"}),

        # Dynamic UI Control Engine primitives & compound requests (Universal Open-Screen Agent)
        (r"\b(open\s+youtube\s*,\s*search\s+(for\s+)?(?P<query>.+)\s*(,|and)\s*(play|open)\s+(the\s+)?(first|1st)\s+video)\b", "dynamic_ui_control", {}),
        (r"\b(search\s+(for\s+)?(?P<query>.+)\s*(,|and)\s*(open|play)\s+(the\s+)?(first|1st)\s+(video|result))\b", "dynamic_ui_control", {}),
        (r"\b(open\s+chrome\s+(and\s+)?(search\s+youtube\s+for|go\s+to\s+youtube).+)\b", "dynamic_ui_control", {}),
        (r"\b(go\s+to\s+youtube|open\s+youtube\b)", "dynamic_ui_control", {"command": "open YouTube"}),
        (r"\b(search\s+youtube\s+for\s+(?P<query>.+))\b", "dynamic_ui_control", {}),
        (r"\b(open\s+(the\s+)?(first|1st)\s+(video|result|useful\s+result)|play\s+(the\s+)?(most\s+)?relevant\s+one)\b", "dynamic_ui_control", {"command": "open the first video"}),
        (r"\b(find\s+a\s+.+video\s+and\s+play\s+.+)\b", "dynamic_ui_control", {}),
        (r"\b(click\s+that|open\s+that|select\s+that|click\s+this)\b", "dynamic_ui_control", {"command": "click that"}),
        (r"\b(go\s+back|previous\s+page|back\s+page)\b", "dynamic_ui_control", {"command": "go back"}),
        (r"\b(search\s+for\s+something\s+else)\b", "dynamic_ui_control", {"command": "search for something else"}),
        # Screen Learning & Command Creation
        (r"\b(learn\s+(how\s+to\s+control|to\s+control|the\s+commands\s+for)?\s*(this\s+)?(screen|window|app|page))\b", "dynamic_ui_control", {"command": "learn how to control this screen"}),
        (r"\b(create\s+(the\s+)?commands\s+(for|from)\s+(this\s+)?(screen|window|app|page))\b", "dynamic_ui_control", {"command": "create commands for this screen"}),
        (r"\b(how\s+do\s+i\s+control\s+this\s+(screen|window|app)|what\s+can\s+i\s+do\s+(here|on\s+this\s+screen))\b", "dynamic_ui_control", {"command": "learn how to control this screen"}),
        # Browser Search & Navigation (Specific patterns before generic search)
        (r"\b(open\s+)?(chrome|browser|safari|google)\s+(and\s+)?(search\s+for|search|find)\s+(?P<query>.+)", "browser_search", {"browser": "Google Chrome"}),
        (r"\bsearch\s+(on|in|with)\s+(chrome|browser|safari|google)\s+(for\s+)?(?P<query>.+)", "browser_search", {"browser": "Google Chrome"}),
        (r"\b(search\s+for|google)\s+(?P<query>.+)\s+(on|in)\s+(chrome|browser|safari|google)\b", "browser_search", {"browser": "Google Chrome"}),
        (r"\bopen\s+youtube\s+(and\s+)?(search\s+for|search)\s+(?P<query>.+)", "browser_search", {"browser": "Google Chrome", "engine": "youtube"}),
        (r"\bsearch\s+(on|in)\s+youtube\s+(for\s+)?(?P<query>.+)", "browser_search", {"browser": "Google Chrome", "engine": "youtube"}),
        (r"\bsearch\s+(for\s+)?(?P<query>.+)\s+(on|in)\s+youtube\b", "browser_search", {"browser": "Google Chrome", "engine": "youtube"}),
        (r"\b(open\s+)?(chrome\s+)?(and\s+)?(search\s+for|open)\s+(the\s+)?youtube\b", "open_url", {"url": "https://www.youtube.com", "browser": "Google Chrome"}),

        # Universal Direct Search (e.g. "Can you search Telugu movies", "Search Telugu movies", "search python")
        (r"^(can\s+you\s+)?(please\s+)?(search\s+for|search|find|lookup)\s+(?P<query>[^,\.\?!]+)$", "dynamic_ui_control", {}),
        (r"\b(search\s+for|search)\s+(?P<query>[a-zA-Z0-9_\- ]{3,50})\b", "dynamic_ui_control", {}),

        # Screen Scrolling & Movement
        (r"\b(scroll\s+down\s+a\s+bit|scroll\s+down|move\s+down|page\s+down|go\s+down)\b", "screen_scroll", {"direction": "down"}),
        (r"\b(scroll\s+up\s+a\s+bit|scroll\s+up|move\s+up|page\s+up|go\s+up)\b", "screen_scroll", {"direction": "up"}),
        (r"\b(scroll\s+to\s+top|move\s+to\s+top|top\s+of\s+(the\s+)?page|go\s+to\s+top)\b", "screen_scroll", {"direction": "top"}),
        (r"\b(scroll\s+to\s+bottom|move\s+to\s+bottom|bottom\s+of\s+(the\s+)?page|go\s+to\s+bottom)\b", "screen_scroll", {"direction": "bottom"}),

        # Screen Element, Option & Video Clicking
        (r"\b(click|play|open|select|choose)\s+(the\s+)?(first|1st)\s+(video|result|one|link|item|option|button)\b", "screen_click", {"target": "first_video", "index": 1}),
        (r"\b(click|play|open|select|choose)\s+(the\s+)?(second|2nd)\s+(video|result|one|link|item|option|button)\b", "screen_click", {"target": "second_video", "index": 2}),
        (r"\b(click|play|open|select|choose)\s+(the\s+)?(third|3rd)\s+(video|result|one|link|item|option|button)\b", "screen_click", {"target": "third_video", "index": 3}),
        (r"\b(click|play|open|select|choose)\s+(the\s+)?(option|result|item|video)\s+(?P<index>\d+)\b", "screen_click", {"target": "video_by_index"}),
        (r"\b(click|play)\s+video\s+(?P<index>\d+)\b", "screen_click", {"target": "video_by_index"}),

        # Marked Frame & On-Screen Card/Tool Control (App Store, Safari, Finder cards, tools, buttons)
        (r"\b(mark|scan)\s+(the\s+)?(screen|window|tools|frames)\b", "mark_screen_tools", {}),
        (r"\b(what|which)\s+(tools|cards|frames|items)\s+(are\s+on\s+screen|are\s+marked)\b", "mark_screen_tools", {}),
        (r"\b(click|open|use|select|get)\s+(the\s+)?(card|frame|item)\s+(?P<target>\d+)\b", "marked_frame_control", {"action": "click"}),
        (r"\b(click|open|use|select|get)\s+(the\s+)?frame\s+(?P<target>\d+)\b", "marked_frame_control", {"action": "click"}),
        (r"\b(use|open|click|get|install|download|select)\s+(the\s+)?(app\s+|game\s+|card\s+|tool\s+)?(?P<target>truf\s+cads|truf\s+cards|balatro\+?|art\s+of\s+war|solitaire|itrix|mental\s+math|discover|arcade|create|work|play|categories|updates)\b", "marked_frame_control", {}),
        (r"\b(use|get|install|download)\s+(the\s+)?(?P<target>[a-zA-Z0-9_\- ']{2,40})\b", "marked_frame_control", {"action": "get"}),
        (r"\b(click\s+(on\s+)?|open\s+)(the\s+)?(card|tool|button)\s+(?P<target>[a-zA-Z0-9_\- ']{2,40})\b", "marked_frame_control", {"action": "click"}),

        # Apple Notes Agent & Screen Control
        (r"\b(create|make|write)\s+(a\s+)?note\s+titled\s+(?P<title>[^,\.]+)\s+(with|saying|containing)\s+(?P<content>.+)", "notes_control", {"action": "create"}),
        (r"\b(create|make|write)\s+(a\s+)?note\s+titled\s+(?P<title>.+)", "notes_control", {"action": "create"}),
        (r"\b(create|make|write)\s+(a\s+)?(new\s+)?note\s*:\s*(?P<content>.+)", "notes_control", {"action": "create"}),
        (r"\b(take\s+(a\s+)?note|create\s+(a\s+)?note|new\s+note)\s+(for\s+|about\s+|on\s+)?(?P<content>.+)", "notes_control", {"action": "create"}),
        (r"\b(new\s+note|create\s+note|take\s+note)\b", "notes_control", {"action": "create", "title": "New Note"}),
        (r"\b(add\s+(a\s+)?checklist\s+to\s+note|add\s+checklist|checklist\s+note)\s*(:\s*|\s+for\s+|\s+with\s+)?(?P<content>.+)", "notes_control", {"action": "checklist"}),
        (r"\b(append\s+to\s+note|write\s+to\s+note|write\s+in\s+note)\s*(:\s*|\s+)?(?P<content>.+)", "notes_control", {"action": "append"}),
        (r"\b(search\s+notes\s+(for\s+)?|find\s+in\s+notes\s+)(?P<query>.+)", "notes_control", {"action": "search"}),
        (r"\b(read\s+(my\s+)?(latest\s+)?note|read\s+back\s+note|speak\s+note)\b", "notes_control", {"action": "read"}),
        (r"\b(list\s+(all\s+)?(my\s+)?notes|show\s+(all\s+)?notes)\b", "notes_control", {"action": "list"}),
        (r"\b(discover|what\s+are\s+the|show)\s+(the\s+)?(notes\s+tools|note\s+window\s+tools|tools\s+in\s+notes)\b", "notes_control", {"action": "discover_tools"}),
        (r"\b(notes\s+screen\s+tools|note\s+tools)\b", "notes_control", {"action": "discover_tools"}),

        # Video & Media Playback Control
        (r"\b(pause|freeze|stop)\s*(the\s+)?(video|playback|movie|media|song)?\b", "media_control", {"action": "pause"}),
        (r"\b(play|resume|unpause|start)\s*(the\s+)?(video|playback|movie|media|song)?\b", "media_control", {"action": "play"}),
        (r"\b(mute|unmute)\s*(the\s+)?(video|playback|stream)\b", "media_control", {"action": "mute"}),
        (r"\b(full\s*screen|exit\s+fullscreen|theater\s+mode)\b", "media_control", {"action": "fullscreen"}),
        (r"\b(next\s+video|skip\s+video|skip\s+ad|next\s+song)\b", "media_control", {"action": "next"}),

        # Window & Tab Management
        (r"\b(switch\s+to|focus|bring\s+to\s+front)\s+(?P<app_name>[a-zA-Z0-9_\-\. ]+)\b", "window_control", {"action": "focus"}),
        (r"\b(minimize\s+window|minimize)\b", "window_control", {"action": "minimize"}),
        (r"\b(maximize\s+window|maximize|zoom\s+window)\b", "window_control", {"action": "maximize"}),
        (r"\b(go\s+back|back\s+page|previous\s+page)\b", "browser_control", {"action": "back"}),
        (r"\b(go\s+forward|forward\s+page|next\s+page)\b", "browser_control", {"action": "forward"}),

        # Browser Search & Navigation
        (r"\b(open\s+)?(chrome|browser|safari|google)\s+(and\s+)?(search\s+for|search|find)\s+(?P<query>.+)", "browser_search", {"browser": "Google Chrome"}),
        (r"\bsearch\s+(on|in|with)\s+(chrome|browser|safari|google)\s+(for\s+)?(?P<query>.+)", "browser_search", {"browser": "Google Chrome"}),
        (r"\b(search\s+for|google)\s+(?P<query>.+)\s+(on|in)\s+(chrome|browser|safari|google)\b", "browser_search", {"browser": "Google Chrome"}),
        (r"\bopen\s+(website|url|site|link)\s+(?P<url>[^\s]+)", "open_url", {"browser": "Google Chrome"}),
        (r"\bopen\s+(?P<url>https?://[^\s]+)", "open_url", {"browser": "Google Chrome"}),
        (r"\bopen\s+(?P<url>[a-zA-Z0-9_\-]+\.(com|org|net|io|ai|co|edu|gov|in))(\b|/)", "open_url", {"browser": "Google Chrome"}),
        (r"\b(open\s+(a\s+)?new\s+tab|new\s+tab)\b", "browser_control", {"action": "new_tab"}),
        (r"\b(close\s+(the\s+)?(active\s+)?tab|close\s+tab)\b", "browser_control", {"action": "close_tab"}),
        (r"\b(reload\s+(the\s+)?(page|tab)|refresh\s+(the\s+)?(page|tab)|reload\s+chrome|refresh\s+chrome)\b", "browser_control", {"action": "reload"}),

        # Device Control: Wi-Fi, Bluetooth, Volume, Brightness, Appearance, and Power
        # Wi-Fi
        (r"\b(turn\s+on|enable|start|activate)\s+(the\s+)?(wi[- ]?fi|wifi|wireless|wife)\b", "wifi_control", {"action": "on"}),
        (r"\b(turn\s+off|disable|stop|deactivate)\s+(the\s+)?(wi[- ]?fi|wifi|wireless|wife)\b", "wifi_control", {"action": "off"}),
        (r"\b(wi[- ]?fi|wifi|wife)\s+(on|enable)\b", "wifi_control", {"action": "on"}),
        (r"\b(wi[- ]?fi|wifi|wife)\s+(off|of|disable)\b", "wifi_control", {"action": "off"}),
        (r"\b(toggle|switch)\s+(the\s+)?(wi[- ]?fi|wifi|wireless|wife)\b", "wifi_control", {"action": "toggle"}),
        (r"\b(wi[- ]?fi|wifi|wife)\s+(of|off)\s*(and)?\s*on\b", "wifi_control", {"action": "status"}),
        (r"\b(wi[- ]?fi|wifi|wife)\s+on\s*(and)?\s*(of|off)\b", "wifi_control", {"action": "status"}),
        (r"\b(check\s+(the\s+)?(wi[- ]?fi|wifi|wireless|wife)|(wi[- ]?fi|wifi|wife)\s+status)\b", "wifi_control", {"action": "status"}),

        # Bluetooth
        (r"\b(turn\s+on|enable|start|activate)\s+(the\s+)?bluetooth\b", "bluetooth_control", {"action": "on"}),
        (r"\b(turn\s+off|disable|stop|deactivate)\s+(the\s+)?bluetooth\b", "bluetooth_control", {"action": "off"}),
        (r"\bbluetooth\s+(on|enable)\b", "bluetooth_control", {"action": "on"}),
        (r"\bbluetooth\s+(off|disable)\b", "bluetooth_control", {"action": "off"}),
        (r"\b(toggle|switch)\s+(the\s+)?bluetooth\b", "bluetooth_control", {"action": "toggle"}),
        (r"\b(check\s+(the\s+)?bluetooth|bluetooth\s+status)\b", "bluetooth_control", {"action": "status"}),

        # Volume & Sound
        (r"\b(set|change)\s+(the\s+)?(volume|sound|audio)\s+to\s+(?P<level>\d+)\b", "volume_control", {"action": "set"}),
        (r"\b(volume|sound|audio)\s+(to\s+)?(?P<level>\d+)%?\b", "volume_control", {"action": "set"}),
        (r"\b(increase|raise|turn\s+up|louder)\s+(the\s+)?(volume|sound|audio)\b", "volume_control", {"action": "up"}),
        (r"\bvolume\s+up\b", "volume_control", {"action": "up"}),
        (r"\b(decrease|lower|turn\s+down|softer)\s+(the\s+)?(volume|sound|audio)\b", "volume_control", {"action": "down"}),
        (r"\bvolume\s+down\b", "volume_control", {"action": "down"}),
        (r"\b(mute\s+(the\s+)?(volume|sound|audio|speakers?)|mute\s+device|silence\s+device)\b", "volume_control", {"action": "mute"}),
        (r"\b(unmute\s+(the\s+)?(volume|sound|audio|speakers?)|unmute\s+device)\b", "volume_control", {"action": "unmute"}),
        (r"\b(what\s+is\s+(the\s+)?volume|check\s+(the\s+)?volume|volume\s+status)\b", "volume_control", {"action": "get"}),

        # Brightness
        (r"\b(set|change)\s+(the\s+)?(brightness|screen\s+light)\s+to\s+(?P<level>\d+)\b", "brightness_control", {"action": "set"}),
        (r"\b(brightness|screen\s+light)\s+(to\s+)?(?P<level>\d+)%?\b", "brightness_control", {"action": "set"}),
        (r"\b(increase|raise|turn\s+up|brighter)\s+(the\s+)?(brightness|display\s+light|screen)\b", "brightness_control", {"action": "up"}),
        (r"\bbrightness\s+up\b", "brightness_control", {"action": "up"}),
        (r"\b(decrease|lower|turn\s+down|dim)\s+(the\s+)?(brightness|display\s+light|screen)\b", "brightness_control", {"action": "down"}),
        (r"\bbrightness\s+down\b", "brightness_control", {"action": "down"}),
        (r"\b(max\s+brightness|maximum\s+brightness|full\s+brightness)\b", "brightness_control", {"action": "max"}),
        (r"\b(min\s+brightness|minimum\s+brightness|lowest\s+brightness)\b", "brightness_control", {"action": "min"}),

        # Dark Mode / Appearance
        (r"\b(turn\s+on|enable|switch\s+to|activate)\s+dark\s+mode\b", "dark_mode_control", {"action": "on"}),
        (r"\b(turn\s+off|disable|deactivate)\s+dark\s+mode\b", "dark_mode_control", {"action": "off"}),
        (r"\b(turn\s+on|enable|switch\s+to|activate)\s+light\s+mode\b", "dark_mode_control", {"action": "off"}),
        (r"\b(toggle|switch)\s+(dark\s+mode|appearance|theme)\b", "dark_mode_control", {"action": "toggle"}),
        (r"\bdark\s+mode\s+(on|enable)\b", "dark_mode_control", {"action": "on"}),
        (r"\bdark\s+mode\s+(off|disable)\b", "dark_mode_control", {"action": "off"}),

        # Power, Lock, Sleep, Restart, Shutdown
        (r"\b(lock\s+(the\s+)?(screen|mac|device|computer)|lock\s+my\s+(mac|screen|computer))\b", "device_power", {"action": "lock"}),
        (r"\b(sleep\s+(the\s+)?(device|mac|computer)|put\s+(the\s+)?(device|mac|computer)\s+to\s+sleep)\b", "device_power", {"action": "sleep"}),
        (r"\b(turn\s+off\s+(the\s+)?screen|display\s+sleep|screen\s+sleep)\b", "device_power", {"action": "display_sleep"}),
        (r"\b(restart\s+(the\s+)?(device|mac|computer|system)|reboot\s+(the\s+)?(device|mac|computer|system))\b", "device_power", {"action": "restart"}),
        (r"\b(shut\s*down\s+(the\s+)?(device|mac|computer|system)|power\s+off\s+(the\s+)?(device|mac|computer|system)|power\s+off|turn\s+off\s+(the\s+)?(device|mac|computer))\b", "device_power", {"action": "shutdown"}),

        # Device Overview
        (r"\b(device\s+status|device\s+overview|check\s+(the\s+)?device|hardware\s+status|check\s+hardware)\b", "device_overview", {}),

        # Application Management
        (r"\bopen\s+(application\s+)?(?P<app_name>[a-zA-Z0-9_\-\. ]+)", "open_app", {}),
        (r"\b(close|quit|kill)\s+(application\s+)?(?P<app_name>[a-zA-Z0-9_\-\. ]+)", "close_app", {}),
        (r"\b(search for|search|find)\s+(my\s+)?files?\s+(?P<query>[a-zA-Z0-9_\-\. ]+)", "search_files", {}),
        (r"\bsearch for my project files?\b", "search_files", {"query": "project"}),
        (r"\bsearch (my|for)\s+files?\b", "search_files", {"query": "."}),
        (r"\bsearch my project\b", "search_files", {"query": "project"}),
        (r"\b(take\s+(a\s+)?screenshot|capture\s+(the\s+)?screen|screenshot)\b", "take_screenshot", {}),
        (r"\brun\s+(the|my)?\s*project\b", "run_terminal", {"command": "python -m pytest tests/ || python app/main.py"}),
        (r"\brun\s+terminal\s+(?P<command>.+)", "run_terminal", {}),
    ]

    @classmethod
    def detect(cls, text: str) -> Optional[IntentResult]:
        cleaned = text.strip()
        
        # Handle sleep command bypass
        if "go to sleep" in cleaned.lower():
            return IntentResult(intent="sleep", confidence=1.0)

        for pattern, tool_name, default_params in cls.PATTERNS:
            match = re.search(pattern, cleaned, re.IGNORECASE)
            if match:
                params = dict(default_params)
                named_groups = match.groupdict()
                for k, v in named_groups.items():
                    if v:
                        params[k] = v.strip()
                if tool_name == "dynamic_ui_control" and not params.get("command"):
                    params["command"] = cleaned
                return IntentResult(
                    intent=tool_name,
                    tool_name=tool_name,
                    parameters=params,
                    confidence=0.95
                )
        return None
