import os
import subprocess
from typing import List
from app.utils.platform import is_macos, is_windows
from app.utils.logger import get_logger

logger = get_logger("application_manager")


class ApplicationManager:
    """Manages application discovery and lifecycle commands."""

    @staticmethod
    def get_running_applications() -> List[str]:
        running_apps: List[str] = []
        if is_macos():
            try:
                import Cocoa
                ws = Cocoa.NSWorkspace.sharedWorkspace()
                apps = ws.runningApplications()
                # activationPolicy == 0 means NSApplicationActivationPolicyRegular (GUI application)
                running_apps = [a.localizedName() for a in apps if a.activationPolicy() == 0 and a.localizedName()]
            except Exception as e:
                logger.debug(f"NSWorkspace running apps query notice: {e}")

            # Fast native fallback via psutil
            if not running_apps:
                try:
                    import psutil
                    for p in psutil.process_iter(['name', 'exe']):
                        exe = p.info.get('exe') or ''
                        if '.app/Contents/MacOS' in exe:
                            parts = exe.split('.app/Contents/MacOS')[0].split('/')
                            app_name = parts[-1]
                            if app_name and app_name not in running_apps:
                                running_apps.append(app_name)
                except Exception:
                    pass
        return sorted(list(set(running_apps)))

    @staticmethod
    def get_installed_applications() -> List[str]:
        installed: List[str] = []
        if is_macos():
            search_dirs = ["/Applications", "/System/Applications", os.path.expanduser("~/Applications")]
            for d in search_dirs:
                if os.path.isdir(d):
                    try:
                        for entry in os.listdir(d):
                            if entry.endswith(".app"):
                                installed.append(entry[:-4])
                    except Exception:
                        pass
        return sorted(list(set(installed)))
