# ALONE Database & Memory Architecture

## 1. Overview
The `database/` directory centralizes all persistent data storage, relational models, long-term personal memory indices, episodic execution logs, and cloud synchronizers for the ALONE ecosystem.

## 2. Directory Structure
```
ALONE/database/
├── sqlite/                     # Local SQLite Databases
│   ├── alone.db                # Master relational database (user preferences, sessions, chats)
│   └── stone_research.db       # Stone episodic execution, task states, and research records
├── memory/                     # Long-Term Personal Memory Core
│   ├── service.py              # MemoryService facade coordinating all memory operations
│   ├── classifier.py           # Multi-category memory classifier (facts, prefs, tasks)
│   ├── models.py               # Domain models for memories, preferences, and profiles
│   ├── index.py                # Inverted index & dense vector similarity search
│   ├── decay.py                # Temporal decay & expiration manager
│   ├── importance.py           # Multi-factor importance scoring engine
│   └── repository.py           # Memory persistence & retrieval layer
├── storage_engine/             # Database Connection & Query Repositories
│   ├── database.py             # Atomic connection pool manager & SQLite pragmas
│   └── repository.py           # High-performance transaction wrappers
├── schemas/                    # Relational Schemas & Migrations
│   └── schema.sql              # Master DDL table definitions and indices
└── supabase/                   # Cloud Synchronization & Remote Schemas
    └── migrations/             # Remote Postgres migrations and auth schemas
```

## 3. Key Capabilities
- **Hybrid Relational + Vector Storage**: Fast relational queries alongside dense semantic vector retrieval.
- **Cognitive Memory Lifecycle**: Dynamic importance scoring combined with temporal decay to keep working memory fresh while preserving core facts.
- **Atomic Persistence**: Thread-safe WAL-mode SQLite connections with zero data loss guarantees.
