import logging
import sys
from typing import Any, Dict
from rich.logging import RichHandler


def setup_logging(level: str = "INFO", structured: bool = False) -> None:
    """Configures structured application logging with Rich console formatting."""
    log_level = getattr(logging, level.upper(), logging.INFO)
    
    root_logger = logging.getLogger()
    root_logger.setLevel(log_level)

    # Clear existing handlers
    root_logger.handlers.clear()

    # Format handler
    rich_handler = RichHandler(
        rich_tracebacks=True,
        markup=True,
        show_time=True,
        show_path=False
    )
    formatter = logging.Formatter("%(message)s", datefmt="[%X]")
    rich_handler.setFormatter(formatter)
    root_logger.addHandler(rich_handler)


def log_action(
    command: str,
    tool: str,
    status: str,
    verification: str,
    session_id: str = "default",
    device: str = "local",
    error: str = ""
) -> None:
    """Logs structured action events compliant with ALONE specification."""
    logger = logging.getLogger("alone.action")
    msg = (
        f"[bold cyan]action[/bold cyan] command=\"{command}\" "
        f"tool=\"{tool}\" status=\"{status}\" verification=\"{verification}\" "
        f"session_id=\"{session_id}\" device=\"{device}\""
    )
    if error:
        msg += f" error=\"{error}\""
    logger.info(msg)
