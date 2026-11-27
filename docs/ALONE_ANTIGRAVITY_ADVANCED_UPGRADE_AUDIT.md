# ALONE × Antigravity — Advanced Chat Upgrade Audit (`docs/ALONE_ANTIGRAVITY_ADVANCED_UPGRADE_AUDIT.md`)

**Date:** 2026-11-25  
**Installed CLI Verified:** `agy 1.5.17` (`Antigravity ACP Server 1.5.17`, `protocolVersion: 1`)

---

## 1. Baseline Verification (Existing Working Features)

1. **Android (`AloneDigitalAssistantController.kt`, `AloneNeuralCoreScreen.kt`, `AntigravityCloudClient.kt`):**
   - Dispatches voice/text tasks to `automation_tasks`, generates execution plans, streams status, shows approval cards (`WAITING_FOR_APPROVAL`), supports `Cancel`, opens `AssistantArtifactReviewDialog`, and speaks Jarvis summaries.
   - `HomeScreen.kt`, `AloneAssistantActivity.kt`, and `AloneSettingsNavigation.kt` already integrate Antigravity Bridge, Agent Chat, and Automation Workflows.
2. **Mac Daemon (`alone_antigravity_cloud_daemon.py` + `automation/mac_bridge/`):**
   - `AntigravityProcessManager` runs `agy --input-format stream-json --output-format stream-json --dangerously-skip-permissions`.
   - `IdeTranscriptWatcher` mirrors IDE `transcript.jsonl` to `ide_active_session` in Supabase.
3. **Vercel & Supabase (`api/v1/cloud_pipeline_routes.py`, `mcp_server/`, `20261146`):**
   - Authenticated `/v1/cloud/*` task/event/checkpoint/approval endpoints, `POST /mcp`, `agent_connections`, `agent_sessions`, `automation_tasks`, `automation_task_events`, `automation_approvals`, `automation_artifacts`.

---

## 2. Verified ACP Capabilities (`agy acp --stdio` Probe)

Running `agy acp --stdio` with `initialize` (`protocolVersion: 1`) returned:
- `agentInfo`: `{"name": "Antigravity ACP Server", "version": "1.5.17"}`
- `agentCapabilities`:
  - `loadSession: true`
  - `sessionCapabilities`: `resume`, `close`, `load`, `list`, `additionalDirectories`
  - `promptCapabilities`: `image`, `embeddedContext`

---

## 3. Current Limitations vs. Target Advanced Unified Chat

| Capability | Current (Stage 1) | Target (Stage 2–4) |
|---|---|---|
| **Session Continuity** | Each message creates a new `task_cloud_*` and runs a stateless `stream-json` turn | One `alone_conversation_id` maps to one persistent `antigravity_session_id` (`agent_sessions`), reused across follow-ups & resumed on restart |
| **Responses in Chat** | Shows Jarvis 2-sentence summary card (`dispatchAntigravityTask`) | Renders actual Antigravity assistant responses in normal ALONE chat layout + expandable execution/tool steps |
| **Provider Selector** | Implicit routing (`ANTIGRAVITY AGENT` / Mistral bridge) | Explicit provider toggle: `ALONE BRAIN` \| `ANTIGRAVITY AGENT` preserving chat history |
| **Permission Handling** | `AntigravityProcessManager` passes `--dangerously-skip-permissions` | Real ACP permission requests (`session/request_permission`) gated through ALONE Approval UI (no auto-bypass) |
| **Steering & Cancel** | Basic task cancel | Follow-up messages/steering on active session + clean turn cancellation (`session/cancel`) |
