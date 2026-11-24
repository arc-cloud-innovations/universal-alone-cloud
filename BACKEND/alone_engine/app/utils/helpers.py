import uuid
import re
from typing import Union


def format_bytes(size: Union[int, float]) -> str:
    """Formats raw bytes into human readable binary units."""
    if size < 0:
        return "0 B"
    units = ["B", "KB", "MB", "GB", "TB", "PB"]
    idx = 0
    val = float(size)
    while val >= 1024.0 and idx < len(units) - 1:
        val /= 1024.0
        idx += 1
    return f"{val:.1f} {units[idx]}"


def sanitize_command(command: str) -> str:
    """Sanitizes user input command string."""
    return command.strip()


def generate_id(prefix: str = "") -> str:
    """Generates a unique identifier with optional prefix."""
    uid = str(uuid.uuid4())[:8]
    return f"{prefix}_{uid}" if prefix else uid
