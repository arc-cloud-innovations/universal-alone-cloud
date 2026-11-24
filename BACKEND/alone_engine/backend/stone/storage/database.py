"""Database connection and schema setup for Stone Research Core 1.0 (Section 28).

Uses SQLite for zero-dependency, atomic persistence of research sessions, sources,
evidence, and queries.
"""
import sqlite3
import os
from typing import Optional

DEFAULT_DB_PATH = os.path.join(
    os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
    "stone_research.db"
)


class StoneResearchDatabase:
    """Manages SQLite database connections and table migrations."""

    def __init__(self, db_path: Optional[str] = None):
        self.db_path = db_path or os.getenv("STONE_RESEARCH_DB_PATH", DEFAULT_DB_PATH)
        self._mem_conn: Optional[sqlite3.Connection] = None
        if self.db_path == ":memory:":
            self._mem_conn = sqlite3.connect(":memory:")
            self._mem_conn.row_factory = sqlite3.Row
        self._init_db()

    def get_connection(self) -> sqlite3.Connection:
        if self._mem_conn is not None:
            return self._mem_conn
        conn = sqlite3.connect(self.db_path)
        conn.row_factory = sqlite3.Row
        return conn

    def _init_db(self) -> None:
        if self.db_path != ":memory:":
            os.makedirs(os.path.dirname(os.path.abspath(self.db_path)), exist_ok=True)

        conn = self.get_connection()
        cursor = conn.cursor()
        cursor.executescript("""
        CREATE TABLE IF NOT EXISTS research_sessions (
            research_id TEXT PRIMARY KEY,
            question TEXT NOT NULL,
            status TEXT NOT NULL,
            answer TEXT NOT NULL,
            confidence TEXT,
            iterations INTEGER DEFAULT 1,
            research_summary_json TEXT,
            claims_json TEXT,
            citations_json TEXT,
            sources_json TEXT,
            uncertainties_json TEXT,
            follow_ups_json TEXT,
            created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
        );

        CREATE TABLE IF NOT EXISTS research_queries (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            research_id TEXT NOT NULL,
            query_text TEXT NOT NULL,
            iteration INTEGER DEFAULT 1,
            FOREIGN KEY (research_id) REFERENCES research_sessions(research_id)
        );

        CREATE INDEX IF NOT EXISTS idx_research_sessions_created ON research_sessions(created_at);

        -- Stone Research Core 1.1 Extensions
        CREATE TABLE IF NOT EXISTS stone_entities (
            entity_id TEXT PRIMARY KEY,
            name TEXT NOT NULL,
            type TEXT,
            aliases_json TEXT,
            first_seen TIMESTAMP,
            last_seen TIMESTAMP,
            conversation_id TEXT,
            research_ids_json TEXT
        );

        CREATE TABLE IF NOT EXISTS stone_topics (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            conversation_id TEXT NOT NULL,
            primary_topic TEXT,
            secondary_topics_json TEXT,
            current_focus TEXT,
            previous_focus TEXT,
            updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
        );

        CREATE TABLE IF NOT EXISTS stone_claim_relations (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            research_id TEXT NOT NULL,
            source_claim_id TEXT NOT NULL,
            target_claim_id TEXT NOT NULL,
            relation_type TEXT NOT NULL,
            confidence REAL DEFAULT 1.0,
            created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
            FOREIGN KEY (research_id) REFERENCES research_sessions(research_id)
        );

        CREATE TABLE IF NOT EXISTS stone_research_objectives (
            objective_id TEXT PRIMARY KEY,
            research_id TEXT NOT NULL,
            description TEXT NOT NULL,
            status TEXT DEFAULT 'open',
            required_claims_json TEXT,
            evidence_ids_json TEXT,
            FOREIGN KEY (research_id) REFERENCES research_sessions(research_id)
        );

        CREATE TABLE IF NOT EXISTS stone_context_snapshots (
            snapshot_id TEXT PRIMARY KEY,
            conversation_id TEXT NOT NULL,
            research_id TEXT,
            active_entities_json TEXT,
            active_topics_json TEXT,
            context_summary TEXT,
            created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
        );

        CREATE TABLE IF NOT EXISTS stone_research_quality (
            research_id TEXT PRIMARY KEY,
            coverage TEXT,
            evidence TEXT,
            freshness TEXT,
            source_diversity TEXT,
            contradictions TEXT,
            citation_completeness TEXT,
            overall_score REAL,
            created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
            FOREIGN KEY (research_id) REFERENCES research_sessions(research_id)
        );

        CREATE INDEX IF NOT EXISTS idx_stone_entities_conv ON stone_entities(conversation_id);
        CREATE INDEX IF NOT EXISTS idx_stone_topics_conv ON stone_topics(conversation_id);
        CREATE INDEX IF NOT EXISTS idx_claim_relations_res ON stone_claim_relations(research_id);
        CREATE INDEX IF NOT EXISTS idx_objectives_res ON stone_research_objectives(research_id);
        CREATE INDEX IF NOT EXISTS idx_context_snapshots_conv ON stone_context_snapshots(conversation_id);

        -- Stone 2.0 Tool Intelligence Extensions (Section 48)
        CREATE TABLE IF NOT EXISTS stone_tasks (
            task_id TEXT PRIMARY KEY,
            conversation_id TEXT NOT NULL,
            goal TEXT NOT NULL,
            status TEXT NOT NULL,
            plan_json TEXT,
            final_answer TEXT,
            created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
            updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
        );

        CREATE TABLE IF NOT EXISTS stone_task_steps (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            task_id TEXT NOT NULL,
            step_id TEXT NOT NULL,
            tool TEXT NOT NULL,
            arguments_json TEXT,
            depends_on_json TEXT,
            impact TEXT,
            status TEXT DEFAULT 'pending',
            created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
            FOREIGN KEY (task_id) REFERENCES stone_tasks(task_id)
        );

        CREATE TABLE IF NOT EXISTS stone_tool_calls (
            call_id TEXT PRIMARY KEY,
            task_id TEXT NOT NULL,
            step_id TEXT NOT NULL,
            tool_name TEXT NOT NULL,
            arguments_json TEXT,
            created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
            FOREIGN KEY (task_id) REFERENCES stone_tasks(task_id)
        );

        CREATE TABLE IF NOT EXISTS stone_tool_results (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            task_id TEXT NOT NULL,
            step_id TEXT NOT NULL,
            tool_name TEXT NOT NULL,
            status TEXT NOT NULL,
            result_json TEXT,
            error_json TEXT,
            duration_ms INTEGER DEFAULT 0,
            created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
            FOREIGN KEY (task_id) REFERENCES stone_tasks(task_id)
        );

        CREATE TABLE IF NOT EXISTS stone_verifications (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            task_id TEXT NOT NULL,
            step_id TEXT NOT NULL,
            verified INTEGER NOT NULL,
            reason TEXT,
            confidence REAL DEFAULT 1.0,
            evidence_json TEXT,
            created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
            FOREIGN KEY (task_id) REFERENCES stone_tasks(task_id)
        );

        CREATE TABLE IF NOT EXISTS stone_permissions (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            permission_key TEXT UNIQUE NOT NULL,
            granted_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
        );

        CREATE INDEX IF NOT EXISTS idx_stone_tasks_conv ON stone_tasks(conversation_id);
        CREATE INDEX IF NOT EXISTS idx_stone_tasks_status ON stone_tasks(status);
        CREATE INDEX IF NOT EXISTS idx_stone_tasks_created ON stone_tasks(created_at);
        CREATE INDEX IF NOT EXISTS idx_stone_task_steps_task ON stone_task_steps(task_id);
        CREATE INDEX IF NOT EXISTS idx_stone_tool_results_task ON stone_tool_results(task_id);
        CREATE INDEX IF NOT EXISTS idx_stone_verifications_task ON stone_verifications(task_id);

        -- Stone 3.0 Personal Memory & User Understanding Extensions (Section 26)
        CREATE TABLE IF NOT EXISTS stone_memories (
            id TEXT PRIMARY KEY,
            user_id TEXT NOT NULL,
            type TEXT NOT NULL,
            category TEXT NOT NULL,
            content TEXT NOT NULL,
            structured_data_json TEXT,
            importance REAL DEFAULT 0.5,
            confidence REAL DEFAULT 1.0,
            source TEXT DEFAULT 'conversation',
            project_id TEXT,
            conversation_id TEXT,
            task_id TEXT,
            research_id TEXT,
            created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
            updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
            last_accessed_at TIMESTAMP,
            expires_at TIMESTAMP,
            version INTEGER DEFAULT 1,
            status TEXT DEFAULT 'active'
        );

        CREATE TABLE IF NOT EXISTS stone_memory_versions (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            memory_id TEXT NOT NULL,
            version INTEGER NOT NULL,
            content TEXT NOT NULL,
            structured_data_json TEXT,
            change_source TEXT,
            changed_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
            FOREIGN KEY (memory_id) REFERENCES stone_memories(id)
        );

        CREATE TABLE IF NOT EXISTS stone_conversations (
            conversation_id TEXT PRIMARY KEY,
            user_id TEXT NOT NULL,
            title TEXT,
            project_id TEXT,
            created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
            updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
        );

        CREATE TABLE IF NOT EXISTS stone_conversation_messages (
            message_id TEXT PRIMARY KEY,
            conversation_id TEXT NOT NULL,
            user_id TEXT NOT NULL,
            role TEXT NOT NULL,
            content TEXT NOT NULL,
            metadata_json TEXT,
            timestamp TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
            FOREIGN KEY (conversation_id) REFERENCES stone_conversations(conversation_id)
        );

        CREATE TABLE IF NOT EXISTS stone_conversation_summaries (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            conversation_id TEXT UNIQUE NOT NULL,
            user_id TEXT NOT NULL,
            summary TEXT NOT NULL,
            decisions_json TEXT,
            open_tasks_json TEXT,
            entities_json TEXT,
            updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
            FOREIGN KEY (conversation_id) REFERENCES stone_conversations(conversation_id)
        );

        CREATE TABLE IF NOT EXISTS stone_memory_embeddings (
            memory_id TEXT PRIMARY KEY,
            embedding_json TEXT NOT NULL,
            dimension INTEGER NOT NULL,
            created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
            FOREIGN KEY (memory_id) REFERENCES stone_memories(id)
        );

        CREATE TABLE IF NOT EXISTS stone_memory_access (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            memory_id TEXT NOT NULL,
            accessed_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
            query TEXT,
            user_id TEXT NOT NULL
        );

        CREATE TABLE IF NOT EXISTS stone_memory_deletions (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            memory_id TEXT NOT NULL,
            user_id TEXT NOT NULL,
            scope TEXT,
            reason TEXT,
            deleted_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
        );

        CREATE INDEX IF NOT EXISTS idx_stone_memories_user ON stone_memories(user_id);
        CREATE INDEX IF NOT EXISTS idx_stone_memories_type ON stone_memories(type);
        CREATE INDEX IF NOT EXISTS idx_stone_memories_category ON stone_memories(category);
        CREATE INDEX IF NOT EXISTS idx_stone_memories_project ON stone_memories(project_id);
        CREATE INDEX IF NOT EXISTS idx_stone_memories_task ON stone_memories(task_id);
        CREATE INDEX IF NOT EXISTS idx_stone_memories_status ON stone_memories(status);
        CREATE INDEX IF NOT EXISTS idx_stone_memories_created ON stone_memories(created_at);
        CREATE INDEX IF NOT EXISTS idx_stone_memories_updated ON stone_memories(updated_at);
        CREATE INDEX IF NOT EXISTS idx_conv_messages_conv ON stone_conversation_messages(conversation_id);
        """)
        conn.commit()
        if self._mem_conn is None:
            conn.close()


# Default singleton instance
db = StoneResearchDatabase()
