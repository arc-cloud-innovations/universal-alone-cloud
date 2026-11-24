# ALONE — Modular Layered Monorepo Architecture

## Overview
ALONE connects **Frontend Clients** (Android Jetpack Compose + Web Dashboard), **FastAPI Backend** (`BACKEND/alone_engine`), **Modular Neural RAG Engine** (`neural_engine/`), and **Dual-Database Storage** (Supabase PostgreSQL + `pgvector`) through strict shared schemas.

## Directory Structure

```text
ALONE/
├── shared/data_contracts.json              # Canonical field names & API contracts
├── FRONTEND/
│   ├── ANDROID/alone/                      # Android app (CapabilityRouter -> ChatToolExecutor)
│   └── WEB/                                # Web Dashboard (Present, Past, Forecast)
│       ├── index.html
│       └── src/services/api.js             # Central HTTP connector -> /api/v1/rag/*
├── BACKEND/alone_engine/
│   ├── api/
│   │   ├── index.py                        # FastAPI entrypoint (mounts rag_routes)
│   │   └── v1/
│   │       ├── rag_schemas.py              # Strict Pydantic validation
│   │       ├── rag_services.py             # Service orchestration
│   │       └── rag_routes.py               # /api/v1/rag/{health,ingest,analyze,predict,history}
│   └── neural_engine/                      # Modular AI facades (wraps SupabaseRAGMemoryEngine)
│       ├── embeddings/encoder.py           # Chunking + 384-dim semantic vector encoder
│       ├── retrieval/search.py             # Cosine similarity + timestamp filtering
│       ├── analysis/past_present.py        # Past (>24h) vs. Present (<24h) analysis
│       └── prediction/forecaster.py        # Future decision & risk forecasting
├── DATABASE/supabase/migrations/
│   └── 20261132_alone_rag_vector_memory.sql
└── docker-compose.yml                      # One-command local orchestration
```

## How Every Layer Communicates
1. **Frontend -> Backend (`FRONTEND/WEB/src/services/api.js` & Android -> `api/v1/rag_routes.py`)**: Clients never query databases or neural models directly; they call HTTP/JSON endpoints (`/api/v1/rag/ingest`, `/analyze`, `/predict`, `/history`).
2. **Schema Validation (`api/v1/rag_schemas.py`)**: FastAPI + Pydantic validates all inputs (`score` in `[0.0, 1.0]`, non-empty strings, bounded `top_k`) before touching the neural engine.
3. **Service -> Neural Engine (`api/v1/rag_services.py` -> `neural_engine/`)**: Clean modular separation between `embeddings`, `retrieval`, `analysis`, and `prediction`, backed by `SupabaseRAGMemoryEngine`.
4. **Dual-Database Persistence (`DATABASE/supabase/migrations/`)**: Relational metadata (timestamps, `user_id`, `repository_full_name`, `success_score`) and `384`-dim embeddings stay synchronized in Supabase.

