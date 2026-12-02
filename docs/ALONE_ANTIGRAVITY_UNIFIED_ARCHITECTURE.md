# ALONE × Antigravity — Unified Bidirectional Architecture (`docs/ALONE_ANTIGRAVITY_UNIFIED_ARCHITECTURE.md`)

## Current vs. Target Architecture

### Current (One-Way + Passive Transcript Sync)
```
ALONE Android → Vercel /v1/cloud/* → Supabase → macOS Daemon → agy CLI
ALONE Android ← Supabase Polling ← macOS Daemon (IdeTranscriptWatcher)
(Antigravity IDE has NO direct tool access to ALONE)
```

### Target (Unified Bidirectional 3-Layer Integration)
```
┌─────────────────────────────────────────────────────────────────────┐
│                     ANTIGRAVITY IDE (agy v1.5.16)                   │
│   ~/.gemini/config/mcp_config.json ("alone-assistant")              │
└───────────┬─────────────────────────────────────────▲───────────────┘
            │ Layer A: Direct MCP (Streamable HTTP)   │ Layer B: Task
            │ POST /mcp (Tools + OAuth/JWT Scopes)    │ Dispatch (agy)
            ▼                                         │
┌─────────────────────────────────────────────────────┴───────────────┐
│                  VERCEL BACKEND (aloneengine.vercel.app)            │
│  • POST /mcp (MCP Streamable HTTP Server + 14-Tool Registry)        │
│  • /oauth/* (OAuth 2.0 PKCE metadata & token bridge to Supabase)    │
│  • /v1/cloud/* (Existing task, worker, approval & event routes)     │
│  • Reuses: CloudTaskOrchestrator, RAGService, AntigravityCoordinator│
└───────────┬─────────────────────────────────────────▲───────────────┘
            │ Service-Role REST/RPC                   │ Layer C: Events
            ▼                                         │ & Realtime
┌─────────────────────────────────────────────────────┴───────────────┐
│                         SUPABASE CLOUD                              │
│  profiles · authorized_devices · agent_connections · agent_sessions │
│  automation_tasks · automation_task_events · automation_approvals   │
│  automation_artifacts · automation_checkpoints · rag_memories       │
└─────────────────────────────────────────────────────▲───────────────┘
                                                      │
                                                      ▼
┌─────────────────────────────────────────────────────────────────────┐
│                        ALONE ANDROID APP                            │
│  AntigravityCloudClient · AloneDigitalAssistantController · UI      │
└─────────────────────────────────────────────────────────────────────┘
```
