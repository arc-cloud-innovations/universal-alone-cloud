"""
ALONE — Retry Policy
Defines retry limits, backoff intervals, and loop prevention rules.
"""

import time
from typing import Dict, Optional
from app.utils.logger import get_logger

logger = get_logger("recovery.retry_policy")


class RetryPolicy:
    """Enforces strict retry limits to prevent infinite execution loops."""

    def __init__(self, max_retries: int = 2, initial_backoff: float = 0.5):
        self.max_retries = max_retries
        self.initial_backoff = initial_backoff
        self._counts: Dict[str, int] = {}

    def should_retry(self, action_signature: str) -> bool:
        count = self._counts.get(action_signature, 0)
        return count < self.max_retries

    def record_attempt(self, action_signature: str) -> float:
        """Increments attempt count and returns backoff wait seconds."""
        count = self._counts.get(action_signature, 0) + 1
        self._counts[action_signature] = count
        backoff = self.initial_backoff * (2 ** (count - 1))
        logger.info(f"Retry attempt {count}/{self.max_retries} for {action_signature}. Backing off {backoff:.2f}s.")
        time.sleep(backoff)
        return backoff

    def reset(self, action_signature: Optional[str] = None):
        if action_signature:
            self._counts.pop(action_signature, None)
        else:
            self._counts.clear()
