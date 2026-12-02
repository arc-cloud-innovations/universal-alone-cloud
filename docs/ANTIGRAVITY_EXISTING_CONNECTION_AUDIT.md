# ALONE × Antigravity — Existing Connection Audit (`docs/ANTIGRAVITY_EXISTING_CONNECTION_AUDIT.md`)

**Date:** 2026-11-25  
**Principle:** Upgrade the existing connection — do **not** rebuild it or introduce duplicate tables/services.

---

## 1. What Is Already Implemented & Working

| Layer | Existing Component | Status | Reusable? |
|---|---|---|---|
| **Android → Cloud** | `AntigravityCloudClient.kt`, `AloneDigitalAssistantController.kt`, `AntigravityTaskCompletionWatcher.kt`, `SupabaseAuthManager.kt` | Working (auto-refreshes JWT, submits tasks to Vercel `/v1/cloud/tasks` with RLS fallback, streams progress, speaks Jarvis summary) | **Yes — Preserve & Reuse** |
| **Vercel Cloud Pipeline** | `BACKEND/alone_engine/api/v1/cloud_pipeline_routes.py`, `orchestration/task_orchestrator.py`, `cloud/queue_manager.py`, `integrations/antigravity/cloud_coordinator.py`, `security/device_auth.py`, `security/request_signing.py` | Implemented & tested (`6/6 pytest` passing); manages `agent_connections`, `agent_workspaces`, `agent_sessions`, `automation_tasks`, `automation_task_events`, `automation_approvals`, `automation_artifacts`, `automation_checkpoints` | **Yes — Preserve & Extend** |
| **Neural RAG Memory** | `BACKEND/alone_engine/api/v1/rag_routes.py`, `rag_services.py` (`RAGService.history()`, `VectorRetriever.search()`) | Implemented & wired to Supabase pgvector | **Yes — Reuse for `alone_search_memory`** |
| **macOS Daemon & Bridge** | `alone_antigravity_cloud_daemon.py`, `automation/mac_bridge/` (`AntigravityBridge`, `ProcessManager`, `SessionManager`, `WorkspaceManager`, `PermissionManager`, `IdeTranscriptWatcher`) | Working (`agy v1.5.16 stream-json` execution + live transcript sync) | **Yes — Preserve & Extend** |
| **Supabase Identity & Devices** | `public.profiles` (`20260928`), `public.authorized_devices` (`20261028`), `public.automation_*` (`20261141`, `20261145`, `20261146`) | Implemented | **Yes — Reuse 100%** |

---

## 2. Specific Audit Answers

1. **Does an MCP server already exist?**
   - **No.** `~/.gemini/config/mcp_config.json` exists and is currently empty (`{"mcpServers": {}}`), and `BACKEND/alone_engine/api/` has no `/mcp` endpoint.
2. **Can Antigravity IDE currently access ALONE directly?**
   - **No.** Antigravity cannot currently discover or invoke ALONE tools (profile, RAG memory, tasks, approvals, notifications, artifacts). Communication is currently one-way (ALONE → Antigravity) plus passive `transcript.jsonl` watching.
3. **Can ALONE currently dispatch tasks to Antigravity?**
   - **Yes.** `AloneDigitalAssistantController` → `AntigravityCloudClient` → Supabase/Vercel → `alone_antigravity_cloud_daemon.py` → `AntigravityBridge` (`agy`).
4. **What is incomplete?**
   - No `POST /mcp` Streamable HTTP endpoint on Vercel.
   - No OAuth 2.0 PKCE / scoped token validation for MCP (`alone.profile.read`, `alone.memory.read`, `alone.tasks.read/write`, etc.).
   - No unified `alone_send_message` / `alone_notify_user` bridge back into `automation_task_events` / Android assistant.
   - Connection state machine in `agent_connections` currently only has 4 states (`ONLINE`, `BUSY`, `OFFLINE`, `RECONNECTING`) instead of the full 9-state lifecycle (`DISCONNECTED`, `CONNECTING`, `AUTHENTICATING`, `CONNECTED`, `IDLE`, `BUSY`, `RECONNECTING`, `ERROR`, `REVOKED`).
   - `~/.gemini/config/mcp_config.json` is not yet configured for `alone-assistant`.
