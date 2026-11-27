# ALONE × Antigravity — Advanced Chat Audit (`docs/ALONE_ANTIGRAVITY_ADVANCED_CHAT_AUDIT.md`)

**Date:** 2026-11-25  
**Scope:** Phase 0 Baseline Verification of Existing Chat Connection & 5-Priority Advanced Upgrade

---

## 1. Existing Message & Response Flow (Verified)

```
ALONE Chat (AloneNeuralCoreScreen.kt)
  → AloneDigitalAssistantController.submitQuery() / dispatchAntigravityTask()
  → AntigravityCloudClient.submitTask() (Vercel /v1/cloud/tasks or RLS Supabase)
  → automation_tasks (Supabase)
  → alone_antigravity_cloud_daemon.py (claims task, runs AntigravityBridge.execute_acp_conversation_stream)
  → agy acp --stdio (Antigravity ACP Server v1.5.17)
  → automation_task_events + automation_tasks.result_summary
  → AntigravityCloudClient.streamTaskProgress()
  → AloneDigitalAssistantController → AloneNeuralCoreScreen
```

---

## 2. Gaps Identified from Live Screenshot & Code Inspection

1. **Streaming Response Text Not Shown Live:** `streamTaskProgress()` only read `finalSummary` on completion instead of assembling streamed `ASSISTANT_CHUNK`s while running.
2. **Execution Details Stripped Completely:** `steps = emptyList()` removed the ability to expand tool calls / commands / diffs when desired (should be collapsed by default, expandable on tap).
3. **Session Continuity Wiring:** `AntigravityCloudClient.submitTask()` did not pass `currentChatSessionId` into `agent_session_id`, so each message started a fresh ACP session instead of reusing the active conversation.
4. **Feature & Task Status Queries:** Asking `"updated features status"` or `"what is running"` did not query real `automation_tasks` + `automation_verification_reports` evidence.
5. **Hardcoded `1.5.14` Label:** `AntigravityCloudClient.fetchIdeSessionTurns()` still hardcoded `"Google Antigravity agy v1.5.14"`.

---

## 3. Incremental Upgrade Plan

1. **Daemon (`alone_antigravity_cloud_daemon.py`):** Stream `AGENT_RESPONSE` deltas + `TOOL_CALL` events from ACP, and reuse `agent_session_id` (`conversation_id`).
2. **Android Client (`AntigravityCloudClient.kt`):** Pass `agentSessionId` on `submitTask()`, parse streamed `ASSISTANT_CHUNK` / `AGENT_RESPONSE` text live, and add `fetchRecentTasksSummary()` for verified status queries.
3. **Controller (`AloneDigitalAssistantController.kt`):** Render live Antigravity response text in chat, keep `turn.steps` for expandable details, handle follow-up messages while running, and answer status queries from real Supabase records.
4. **UI (`AloneNeuralCoreScreen.kt`):** Re-enable collapsible (default-collapsed) `Execution Details (N)` accordion inside `AssistantAntigravityOutputCard`.
