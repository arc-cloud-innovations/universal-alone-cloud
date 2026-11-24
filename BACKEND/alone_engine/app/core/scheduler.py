"""
ALONE — Task Scheduler
Handles deferred and recurring task scheduling with security validation.
"""

import time
import threading
from typing import Dict, List, Callable, Optional, Any
from pydantic import BaseModel, Field
from app.utils.logger import get_logger

logger = get_logger("core.scheduler")


class ScheduledTask(BaseModel):
    schedule_id: str
    user_command: str
    trigger_timestamp: float
    recurring_seconds: Optional[float] = None
    enabled: bool = True
    metadata: Dict[str, Any] = Field(default_factory=dict)


class Scheduler:
    """Schedules deferred or periodic user requests adhering to the central security boundary."""

    _instance: Optional["Scheduler"] = None

    def __init__(self):
        self._schedules: Dict[str, ScheduledTask] = {}
        self._executor_callback: Optional[Callable[[str], None]] = None
        self._running = False
        self._lock = threading.Lock()
        self._thread: Optional[threading.Thread] = None

    @classmethod
    def get_instance(cls) -> "Scheduler":
        if cls._instance is None:
            cls._instance = cls()
        return cls._instance

    def set_executor(self, callback: Callable[[str], None]):
        self._executor_callback = callback

    def start(self):
        with self._lock:
            if not self._running:
                self._running = True
                self._thread = threading.Thread(target=self._run_loop, daemon=True, name="alone-scheduler")
                self._thread.start()
                logger.info("Scheduler background loop started.")

    def stop(self):
        with self._lock:
            self._running = False

    def schedule_in(self, delay_seconds: float, user_command: str, schedule_id: Optional[str] = None) -> str:
        """Schedules a task to run after delay_seconds."""
        import uuid
        sid = schedule_id or str(uuid.uuid4())[:8]
        task = ScheduledTask(
            schedule_id=sid,
            user_command=user_command,
            trigger_timestamp=time.time() + delay_seconds
        )
        self._schedules[sid] = task
        logger.info(f"Scheduled task '{user_command}' to execute in {delay_seconds:.1f}s (ID: {sid})")
        return sid

    def cancel(self, schedule_id: str) -> bool:
        if schedule_id in self._schedules:
            del self._schedules[schedule_id]
            logger.info(f"Cancelled schedule {schedule_id}")
            return True
        return False

    def list_schedules(self) -> List[ScheduledTask]:
        return list(self._schedules.values())

    def _run_loop(self):
        while self._running:
            now = time.time()
            due = [t for t in self._schedules.values() if t.enabled and t.trigger_timestamp <= now]

            for task in due:
                logger.info(f"Executing scheduled task: '{task.user_command}' (ID: {task.schedule_id})")
                if self._executor_callback:
                    try:
                        self._executor_callback(task.user_command)
                    except Exception as e:
                        logger.error(f"Error running scheduled task {task.schedule_id}: {e}")

                if task.recurring_seconds:
                    task.trigger_timestamp = now + task.recurring_seconds
                else:
                    self._schedules.pop(task.schedule_id, None)

            time.sleep(1.0)
