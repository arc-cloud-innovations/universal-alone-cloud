import sqlite3
import os
import time
from typing import List, Dict, Any, Optional
from app.database.models import (
    SessionRecord, MessageRecord, CommandRecord, ActionRecord, VerificationRecord, MemoryRecord
)
from app.utils.logger import get_logger

logger = get_logger("database")


class Database:
    """Synchronous SQLite database client for ALONE records and persistence."""

    def __init__(self, db_path: str = "alone.db"):
        self.db_path = db_path
        self._init_db()

    def _get_connection(self) -> sqlite3.Connection:
        conn = sqlite3.connect(self.db_path)
        conn.row_factory = sqlite3.Row
        return conn

    def _init_db(self) -> None:
        """Initializes tables from migration schema."""
        migration_file = os.path.join(os.path.dirname(__file__), "migrations", "001_initial_schema.sql")
        with self._get_connection() as conn:
            if os.path.exists(migration_file):
                with open(migration_file, "r") as f:
                    conn.executescript(f.read())
            conn.commit()
        logger.debug(f"Database initialized at {self.db_path}")

    def save_session(self, session_id: str, created_at: float, last_activity: float, turn_count: int, status: str = "active") -> None:
        with self._get_connection() as conn:
            conn.execute(
                """
                INSERT INTO sessions (session_id, created_at, last_activity, turn_count, status)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT(session_id) DO UPDATE SET
                    last_activity=excluded.last_activity,
                    turn_count=excluded.turn_count,
                    status=excluded.status
                """,
                (session_id, created_at, last_activity, turn_count, status)
            )
            conn.commit()

    def log_message(self, session_id: str, role: str, content: str, tool_used: Optional[str] = None) -> int:
        with self._get_connection() as conn:
            cur = conn.cursor()
            cur.execute(
                """
                INSERT INTO messages (session_id, timestamp, role, content, tool_used)
                VALUES (?, ?, ?, ?, ?)
                """,
                (session_id, time.time(), role, content, tool_used)
            )
            conn.commit()
            return cur.lastrowid or 0

    def log_command(self, session_id: str, raw_command: str, intent: Optional[str] = None, planned_tool: Optional[str] = None) -> int:
        with self._get_connection() as conn:
            cur = conn.cursor()
            cur.execute(
                """
                INSERT INTO commands (session_id, timestamp, raw_command, intent, planned_tool)
                VALUES (?, ?, ?, ?, ?)
                """,
                (session_id, time.time(), raw_command, intent, planned_tool)
            )
            conn.commit()
            return cur.lastrowid or 0

    def log_action(self, session_id: str, tool_name: str, parameters: str, result: str, status: str) -> int:
        with self._get_connection() as conn:
            cur = conn.cursor()
            cur.execute(
                """
                INSERT INTO actions (session_id, timestamp, tool_name, parameters, result, status)
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                (session_id, time.time(), tool_name, parameters, result, status)
            )
            conn.commit()
            return cur.lastrowid or 0

    def log_verification(self, action_id: int, tool_name: str, passed: bool, message: str) -> int:
        with self._get_connection() as conn:
            cur = conn.cursor()
            cur.execute(
                """
                INSERT INTO verification_results (action_id, timestamp, tool_name, passed, message)
                VALUES (?, ?, ?, ?, ?)
                """,
                (action_id, time.time(), tool_name, 1 if passed else 0, message)
            )
            conn.commit()
            return cur.lastrowid or 0

    def set_memory(self, key: str, value: str, category: str = "preference") -> None:
        now = time.time()
        with self._get_connection() as conn:
            conn.execute(
                """
                INSERT INTO memory (key, value, category, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT(key) DO UPDATE SET
                    value=excluded.value,
                    category=excluded.category,
                    updated_at=excluded.updated_at
                """,
                (key, value, category, now, now)
            )
            conn.commit()

    def get_memory(self, key: str) -> Optional[str]:
        with self._get_connection() as conn:
            cur = conn.cursor()
            cur.execute("SELECT value FROM memory WHERE key = ?", (key,))
            row = cur.fetchone()
            return row["value"] if row else None

    def list_memories(self, category: Optional[str] = None) -> List[Dict[str, Any]]:
        with self._get_connection() as conn:
            cur = conn.cursor()
            if category:
                cur.execute("SELECT key, value, category, updated_at FROM memory WHERE category = ?", (category,))
            else:
                cur.execute("SELECT key, value, category, updated_at FROM memory")
            return [dict(row) for row in cur.fetchall()]
