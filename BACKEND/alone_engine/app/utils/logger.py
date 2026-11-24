import logging


def get_logger(name: str) -> logging.Logger:
    """Returns a named logger configured within the ALONE hierarchy."""
    return logging.getLogger(f"alone.{name}")
