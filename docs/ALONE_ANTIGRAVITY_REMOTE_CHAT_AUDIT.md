# ALONE × Antigravity — Remote Chat Infrastructure Audit (`docs/ALONE_ANTIGRAVITY_REMOTE_CHAT_AUDIT.md`)

**Date:** 2026-11-25  
**CLI Verified:** `agy 1.5.17`

---

## 1. Current Infrastructure Findings

1. **Chat Persistence:**
   - Android `AloneRagConversationStore` stores local/RAG conversation turns; `automation_tasks` + `automation_task_events` store task-level execution logs.
   - **Gap:** There are no `alone_chat_conversations` / `alone_chat_messages` or `antigravity_chat_conversations` / `antigravity_chat_messages` tables, nor `conversation_links` or `conversation_message_deliveries` in `supabase/migrations/`.
2. **Existing Execution Runtime (`MAC_AGENT`):**
   - `alone_antigravity_cloud_daemon.py` runs `AntigravityAcpClient` (`agy acp --stdio`, v1.5.17) **headlessly without the Antigravity IDE GUI being open**.
   - Supports `session/new`, `session/load`, `session/prompt`, `session/cancel`, and `session/request_permission`.
3. **Remote Agent CLI (`agy --remote-agent`):**
   - Tested directly: `agy --remote-agent --print "Reply with REMOTE_OK" --output-format stream-json` → **`error: --remote-agent does not support --print yet`**.
4. **Reusable Components:**
   - `SupabaseServiceClient`, `verify_supabase_jwt()`, `AntigravityAcpClient`, `alone_antigravity_cloud_daemon.py`, `AloneDigitalAssistantController`, `SupabaseAuthManager`.
