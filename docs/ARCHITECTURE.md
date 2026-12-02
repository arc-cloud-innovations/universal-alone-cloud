# ALONE Unified Architecture & Communication Guide

## 1. Directory Organization

The ALONE ecosystem is organized into modular top-level directories under `ALONE/`:

```
ALONE/
├── frontend/
│   ├── android/              # Native Android AI Assistant application (Kotlin / Jetpack Compose)
│   └── companion/            # Cross-platform companion interface (arc_cloud_innovations)
├── backend/
│   └── alone_engine/         # Continuous System-Wide Assistant Engine (Python FastAPI v3.0.0)
├── database/
│   ├── alone.db              # Primary SQLite database (sessions, commands, messages, memory)
│   └── schema.sql            # Exported schema definition
├── docs/                     # Architecture & subsystem documentation
└── scripts/
    ├── start_backend.sh      # Starts FastAPI server with database path binding
    └── verify_connection.py  # Automated end-to-end verification suite
```

## 2. AI Brain & Model Routing Architecture (Phase 1)

ALONE utilizes a **provider-neutral AI Brain architecture** where **Ollama** serves as the primary local LLM engine, with cloud providers (such as Mistral) as intelligent fallbacks and multi-task specialists.

```text
ALONE Android (BrainGateway)
           ↓
    ALONE Backend API
           ↓
        AI Brain (AIBrain)
           ↓
      Model Router (ModelRouter)
           ↓
┌───────────────────────────────────────┐
│              Providers                │
│  - Ollama (Local: llama3, mistral,   │
│            deepseek-r1, qwen, phi3)   │
│  - Mistral (Cloud / Fallback)         │
│  - GenericCloudProvider (Extensible)  │
└───────────────────────────────────────┘
           ↓
    Planner / Reasoning Engine
           ↓
    Agent Orchestration Layer
           ↓
    Android Public APIs / System Tools
           ↓
       Real Device Execution
```

### Key Principles:
1. **Ollama is a model provider, NOT the entire ALONE backend.** The Python backend (`alone_engine`) orchestrates reasoning, memory, tool verification, and agent loops.
2. **Model Neutrality**: The system operates with uniform abstractions (`BaseProvider`, `ModelResponse`, `ModelInfo`, `ProviderHealth`).
3. **Task-Specific Routing**: The `RoutingPolicy` dynamically maps task types (`CHAT`, `PLANNING`, `TOOL_SELECTION`, `REASONING`, `CODING`, `RESEARCH`, `FAST_INFERENCE`) to the best-suited model.
4. **Android Brain Gateway**: The Android layer communicates through `BrainGateway` (`RemoteBrainGateway`, `LocalBrain`, `StreamingBrain`), ensuring zero tightly-coupled dependencies on remote AI backends.

## 3. Bidirectional Communication & Fail-Safe Design

### Frontend to Backend (`AloneBackendClient.kt` & `BrainGateway.kt`)
- **Default Base URL**: `http://10.0.2.2:8000` (Android emulator loopback) or host LAN IP.
- **REST Endpoints**:
  - `GET /api/status`: Health check verifying backend state and live database connectivity.
  - `GET /health`: Model router health check across all registered AI providers.
  - `POST /command`: Sends user voice/text commands for engine execution.
  - `POST /api/ai/generate`: Provider-neutral generation routed through Ollama/Mistral.
  - `POST /api/ai/understand`: Structured intent analysis.
  - `POST /api/ai/stream`: Real-time SSE / token streaming.
- **Fail-Safe Mechanism**: If the backend engine is unreachable, `RemoteBrainGateway` immediately falls back to `LocalBrain` on-device rules with zero crashes or blocking delays.

### Backend to Database (`alone_engine -> database/alone.db`)
- Uses `ALONE_DB_PATH` environment variable or standard relative path to connect to `ALONE/database/alone.db`.
- Database includes tables:
  - `sessions`: Session tracking and turn counts
  - `messages`: Conversation history and tools used
  - `commands`: Raw user commands, intents, and planned actions
  - `actions`: Executed tool actions, parameters, status, and results
  - `memory`: Long-term episodic and semantic memory
  - `verification_results`: Post-action verification records

## 3. Scripts & Verification

- **Start Backend Engine**:
  ```bash
  ./ALONE/scripts/start_backend.sh
  ```
- **Run Verification Suite**:
  ```bash
  python3 ./ALONE/scripts/verify_connection.py
  ```
- **Run Android Tests**:
  ```bash
  cd ALONE/frontend/android/alone && ./gradlew testDebugUnitTest
  ```
