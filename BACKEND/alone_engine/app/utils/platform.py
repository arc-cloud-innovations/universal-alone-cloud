import platform
import sys


def is_macos() -> bool:
    return sys.platform == "darwin"


def is_windows() -> bool:
    return sys.platform == "win32"


def is_linux() -> bool:
    return sys.platform.startswith("linux")


def get_platform_name() -> str:
    if is_macos():
        return "macOS"
    elif is_windows():
        return "Windows"
    elif is_linux():
        return "Linux"
    return platform.system()
