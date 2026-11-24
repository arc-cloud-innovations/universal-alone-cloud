"""Stone 3.0 Personal Memory Repository.

Provides atomic persistence, retrieval, versioning, access logging,
and scoped deletion for memories, conversation messages, summaries, and embeddings.
"""

from __future__ import annotations
import json
import sqlite3
from datetime import datetime, timezone
from typing import Any, Dict, List, Optional
from ..storage.database import db, StoneResearchDatabase
from .models import (
    Memory,
    MemoryVersion,
    MemoryStatus,
    ConversationMessage,
    ConversationSummary,
)
from .schemas import MemorySearchFilters


class MemoryRepository:
    """Repository handling all database operations for Stone 3.0 Memory."""

    def __init__(self, database: Optional[StoneResearchDatabase] = None):
        self.db = database or db

    def _get_conn(self) -> sqlite3.Connection:
        return self.db.get_connection()

    def _close_conn(self, conn: sqlite3.Connection) -> None:
        if self.db._mem_conn is None:
            conn.close()

    def create_memory(self, memory: Memory) -> Memory:
        conn = self._get_conn()
        cursor = conn.cursor()
        now_iso = datetime.now(timezone.utc).isoformat()
        created_at_iso = memory.created_at.isoformat() if memory.created_at else now_iso
        updated_at_iso = memory.updated_at.isoformat() if memory.updated_at else now_iso
        expires_at_iso = memory.expires_at.isoformat() if memory.expires_at else None
        last_accessed_iso = memory.last_accessed_at.isoformat() if memory.last_accessed_at else None

        cursor.execute(
            """
            INSERT INTO stone_memories (
                id, user_id, type, category, content, structured_data_json,
                importance, confidence, source, project_id, conversation_id,
                task_id, research_id, created_at, updated_at, last_accessed_at,
                expires_at, version, status
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (
                memory.id,
                memory.user_id,
                memory.type,
                memory.category,
                memory.content,
                json.dumps(memory.structured_data),
                memory.importance,
                memory.confidence,
                memory.source,
                memory.project_id,
                memory.conversation_id,
                memory.task_id,
                memory.research_id,
                created_at_iso,
                updated_at_iso,
                last_accessed_iso,
                expires_at_iso,
                memory.version,
                memory.status,
            ),
        )

        # Also store version 1 in stone_memory_versions
        cursor.execute(
            """
            INSERT INTO stone_memory_versions (
                memory_id, version, content, structured_data_json, change_source, changed_at
            ) VALUES (?, ?, ?, ?, ?, ?)
            """,
            (
                memory.id,
                memory.version,
                memory.content,
                json.dumps(memory.structured_data),
                memory.source,
                created_at_iso,
            ),
        )

        conn.commit()
        self._close_conn(conn)
        return memory

    def get_memory(self, memory_id: str, user_id: Optional[str] = None) -> Optional[Memory]:
        conn = self._get_conn()
        cursor = conn.cursor()
        if user_id:
            cursor.execute(
                "SELECT * FROM stone_memories WHERE id = ? AND user_id = ?",
                (memory_id, user_id),
            )
        else:
            cursor.execute("SELECT * FROM stone_memories WHERE id = ?", (memory_id,))

        row = cursor.fetchone()
        self._close_conn(conn)
        if not row:
            return None
        return self._row_to_memory(row)

    def update_memory(self, memory: Memory, change_source: str = "update") -> Memory:
        conn = self._get_conn()
        cursor = conn.cursor()
        memory.version += 1
        memory.updated_at = datetime.now(timezone.utc)
        now_iso = memory.updated_at.isoformat()
        expires_at_iso = memory.expires_at.isoformat() if memory.expires_at else None
        last_accessed_iso = memory.last_accessed_at.isoformat() if memory.last_accessed_at else None

        cursor.execute(
            """
            UPDATE stone_memories SET
                content = ?,
                category = ?,
                structured_data_json = ?,
                importance = ?,
                confidence = ?,
                project_id = ?,
                task_id = ?,
                research_id = ?,
                updated_at = ?,
                last_accessed_at = ?,
                expires_at = ?,
                version = ?,
                status = ?
            WHERE id = ? AND user_id = ?
            """,
            (
                memory.content,
                memory.category,
                json.dumps(memory.structured_data),
                memory.importance,
                memory.confidence,
                memory.project_id,
                memory.task_id,
                memory.research_id,
                now_iso,
                last_accessed_iso,
                expires_at_iso,
                memory.version,
                memory.status,
                memory.id,
                memory.user_id,
            ),
        )

        # Insert new version record
        cursor.execute(
            """
            INSERT INTO stone_memory_versions (
                memory_id, version, content, structured_data_json, change_source, changed_at
            ) VALUES (?, ?, ?, ?, ?, ?)
            """,
            (
                memory.id,
                memory.version,
                memory.content,
                json.dumps(memory.structured_data),
                change_source,
                now_iso,
            ),
        )

        conn.commit()
        self._close_conn(conn)
        return memory

    def soft_delete_memory(
        self, memory_id: str, user_id: str, scope: str = "direct", reason: str = ""
    ) -> bool:
        conn = self._get_conn()
        cursor = conn.cursor()
        cursor.execute(
            "UPDATE stone_memories SET status = 'deleted', updated_at = ? WHERE id = ? AND user_id = ?",
            (datetime.now(timezone.utc).isoformat(), memory_id, user_id),
        )
        affected = cursor.rowcount
        if affected > 0:
            cursor.execute(
                """
                INSERT INTO stone_memory_deletions (memory_id, user_id, scope, reason)
                VALUES (?, ?, ?, ?)
                """,
                (memory_id, user_id, scope, reason),
            )
        conn.commit()
        self._close_conn(conn)
        return affected > 0

    def hard_delete_memory(self, memory_id: str, user_id: str) -> bool:
        conn = self._get_conn()
        cursor = conn.cursor()
        cursor.execute(
            "DELETE FROM stone_memories WHERE id = ? AND user_id = ?",
            (memory_id, user_id),
        )
        affected = cursor.rowcount
        if affected > 0:
            cursor.execute(
                "DELETE FROM stone_memory_versions WHERE memory_id = ?", (memory_id,)
            )
            cursor.execute(
                "DELETE FROM stone_memory_embeddings WHERE memory_id = ?", (memory_id,)
            )
        conn.commit()
        self._close_conn(conn)
        return affected > 0

    def list_memories(
        self,
        user_id: str,
        filters: Optional[MemorySearchFilters] = None,
        limit: int = 50,
        offset: int = 0,
    ) -> List[Memory]:
        conn = self._get_conn()
        cursor = conn.cursor()
        query = "SELECT * FROM stone_memories WHERE user_id = ?"
        params: List[Any] = [user_id]

        if filters:
            if filters.status:
                query += " AND status = ?"
                params.append(filters.status)
            if filters.type:
                query += " AND type = ?"
                params.append(filters.type)
            if filters.category:
                query += " AND category = ?"
                params.append(filters.category)
            if filters.project_id:
                query += " AND project_id = ?"
                params.append(filters.project_id)
            if filters.task_id:
                query += " AND task_id = ?"
                params.append(filters.task_id)
            if filters.research_id:
                query += " AND research_id = ?"
                params.append(filters.research_id)
            if filters.min_importance is not None:
                query += " AND importance >= ?"
                params.append(filters.min_importance)

        query += " ORDER BY importance DESC, updated_at DESC LIMIT ? OFFSET ?"
        params.extend([limit, offset])

        cursor.execute(query, params)
        rows = cursor.fetchall()
        self._close_conn(conn)
        return [self._row_to_memory(r) for r in rows]

    def get_versions(self, memory_id: str) -> List[MemoryVersion]:
        conn = self._get_conn()
        cursor = conn.cursor()
        cursor.execute(
            "SELECT * FROM stone_memory_versions WHERE memory_id = ? ORDER BY version ASC",
            (memory_id,),
        )
        rows = cursor.fetchall()
        self._close_conn(conn)
        res = []
        for r in rows:
            res.append(
                MemoryVersion(
                    id=r["id"],
                    memory_id=r["memory_id"],
                    version=r["version"],
                    content=r["content"],
                    structured_data=json.loads(r["structured_data_json"] or "{}"),
                    change_source=r["change_source"],
                    changed_at=datetime.fromisoformat(r["changed_at"]),
                )
            )
        return res

    def log_access(self, memory_id: str, user_id: str, query: str = "") -> None:
        conn = self._get_conn()
        cursor = conn.cursor()
        now_iso = datetime.now(timezone.utc).isoformat()
        cursor.execute(
            """
            INSERT INTO stone_memory_access (memory_id, user_id, query, accessed_at)
            VALUES (?, ?, ?, ?)
            """,
            (memory_id, user_id, query, now_iso),
        )
        cursor.execute(
            "UPDATE stone_memories SET last_accessed_at = ? WHERE id = ?",
            (now_iso, memory_id),
        )
        conn.commit()
        self._close_conn(conn)

    def store_message(self, message: ConversationMessage) -> None:
        conn = self._get_conn()
        cursor = conn.cursor()
        cursor.execute(
            """
            INSERT OR IGNORE INTO stone_conversations (conversation_id, user_id, created_at, updated_at)
            VALUES (?, ?, ?, ?)
            """,
            (
                message.conversation_id,
                message.user_id,
                message.timestamp.isoformat(),
                message.timestamp.isoformat(),
            ),
        )
        cursor.execute(
            """
            INSERT INTO stone_conversation_messages (
                message_id, conversation_id, user_id, role, content, metadata_json, timestamp
            ) VALUES (?, ?, ?, ?, ?, ?, ?)
            """,
            (
                message.message_id,
                message.conversation_id,
                message.user_id,
                message.role,
                message.content,
                json.dumps(message.metadata),
                message.timestamp.isoformat(),
            ),
        )
        cursor.execute(
            "UPDATE stone_conversations SET updated_at = ? WHERE conversation_id = ?",
            (datetime.now(timezone.utc).isoformat(), message.conversation_id),
        )
        conn.commit()
        self._close_conn(conn)

    def get_recent_messages(
        self, conversation_id: str, limit: int = 20
    ) -> List[ConversationMessage]:
        conn = self._get_conn()
        cursor = conn.cursor()
        cursor.execute(
            """
            SELECT * FROM stone_conversation_messages
            WHERE conversation_id = ?
            ORDER BY timestamp DESC
            LIMIT ?
            """,
            (conversation_id, limit),
        )
        rows = cursor.fetchall()
        self._close_conn(conn)
        messages = []
        for r in reversed(rows):
            messages.append(
                ConversationMessage(
                    message_id=r["message_id"],
                    conversation_id=r["conversation_id"],
                    user_id=r["user_id"],
                    role=r["role"],
                    content=r["content"],
                    metadata=json.loads(r["metadata_json"] or "{}"),
                    timestamp=datetime.fromisoformat(r["timestamp"]),
                )
            )
        return messages

    def get_summary(self, conversation_id: str) -> Optional[ConversationSummary]:
        conn = self._get_conn()
        cursor = conn.cursor()
        cursor.execute(
            "SELECT * FROM stone_conversation_summaries WHERE conversation_id = ?",
            (conversation_id,),
        )
        row = cursor.fetchone()
        self._close_conn(conn)
        if not row:
            return None
        return ConversationSummary(
            conversation_id=row["conversation_id"],
            user_id=row["user_id"],
            summary=row["summary"],
            decisions=json.loads(row["decisions_json"] or "[]"),
            open_tasks=json.loads(row["open_tasks_json"] or "[]"),
            entities=json.loads(row["entities_json"] or "[]"),
            updated_at=datetime.fromisoformat(row["updated_at"]),
        )

    def save_summary(self, summary: ConversationSummary) -> None:
        conn = self._get_conn()
        cursor = conn.cursor()
        cursor.execute(
            """
            INSERT INTO stone_conversation_summaries (
                conversation_id, user_id, summary, decisions_json, open_tasks_json, entities_json, updated_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(conversation_id) DO UPDATE SET
                summary = excluded.summary,
                decisions_json = excluded.decisions_json,
                open_tasks_json = excluded.open_tasks_json,
                entities_json = excluded.entities_json,
                updated_at = excluded.updated_at
            """,
            (
                summary.conversation_id,
                summary.user_id,
                summary.summary,
                json.dumps(summary.decisions),
                json.dumps(summary.open_tasks),
                json.dumps(summary.entities),
                summary.updated_at.isoformat(),
            ),
        )
        conn.commit()
        self._close_conn(conn)

    def save_embedding(self, memory_id: str, embedding: List[float]) -> None:
        conn = self._get_conn()
        cursor = conn.cursor()
        cursor.execute(
            """
            INSERT OR REPLACE INTO stone_memory_embeddings (memory_id, embedding_json, dimension)
            VALUES (?, ?, ?)
            """,
            (memory_id, json.dumps(embedding), len(embedding)),
        )
        conn.commit()
        self._close_conn(conn)

    def get_embeddings_for_user(self, user_id: str) -> Dict[str, List[float]]:
        conn = self._get_conn()
        cursor = conn.cursor()
        cursor.execute(
            """
            SELECT e.memory_id, e.embedding_json
            FROM stone_memory_embeddings e
            JOIN stone_memories m ON e.memory_id = m.id
            WHERE m.user_id = ? AND m.status = 'active'
            """,
            (user_id,),
        )
        rows = cursor.fetchall()
        self._close_conn(conn)
        embeddings = {}
        for r in rows:
            embeddings[r["memory_id"]] = json.loads(r["embedding_json"])
        return embeddings

    def _row_to_memory(self, row: sqlite3.Row) -> Memory:
        last_acc = (
            datetime.fromisoformat(row["last_accessed_at"])
            if row["last_accessed_at"]
            else None
        )
        expires = (
            datetime.fromisoformat(row["expires_at"])
            if row["expires_at"]
            else None
        )
        created = (
            datetime.fromisoformat(row["created_at"])
            if row["created_at"]
            else datetime.now(timezone.utc)
        )
        updated = (
            datetime.fromisoformat(row["updated_at"])
            if row["updated_at"]
            else datetime.now(timezone.utc)
        )
        return Memory(
            id=row["id"],
            user_id=row["user_id"],
            type=row["type"],
            category=row["category"],
            content=row["content"],
            structured_data=json.loads(row["structured_data_json"] or "{}"),
            importance=row["importance"],
            confidence=row["confidence"],
            source=row["source"],
            created_at=created,
            updated_at=updated,
            last_accessed_at=last_acc,
            expires_at=expires,
            version=row["version"],
            status=row["status"],
            project_id=row["project_id"],
            conversation_id=row["conversation_id"],
            task_id=row["task_id"],
            research_id=row["research_id"],
        )
