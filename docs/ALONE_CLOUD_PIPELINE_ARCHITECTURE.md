# ALONE — Cloud Pipeline Architecture (`docs/ALONE_CLOUD_PIPELINE_ARCHITECTURE.md`)

## 1. End-to-End Bidirectional Architecture

```
+-------------------------------------------------------------------+
|                      1. ALONE ANDROID                             |
|  AloneDigitalAssistantController · AntigravityCloudClient         |
|  SupabaseAuthManager (JWT + AnonKey) · AntigravityTaskWatcher     |
+------------------+--------------------------------+---------------+
                   | HTTPS + Bearer JWT             ^ Realtime + REST
                   v                                | (RLS-scoped)
+-------------------------------------------------------------------+
|                      2. VERCEL BACKEND                            |
|  BACKEND/alone_engine/api/index.py (/v1/cloud/*)                  |
|  - security/: device_auth, request_signing, policy_engine         |
|  - orchestration/: task_orchestrator, state_manager, approvals    |
|  - cloud/: supabase_client (service_role), queue_manager, outbox  |
|  - integrations/antigravity/: connection, session, dispatcher     |
+------------------+--------------------------------+---------------+
                   | Service Role REST/RPC          ^ Worker HTTPS
                   v                                | + HMAC Sign
+-------------------------------------------------------------------+
|                      3. SUPABASE CLOUD                            |
|  authorized_devices · agent_connections · agent_workspaces        |
|  agent_sessions · automation_tasks (durable queue + idempotency)  |
|  automation_task_events (seq #) · automation_checkpoints          |
|  automation_approvals · automation_artifacts · delivery_outbox    |
|  supabase_realtime (Broadcast/Postgres Changes)                   |
+-------------------------------------------------------------------+
                   ^                                |
                   | Worker Poll/Claim + Ack        | Event/Checkpoint
                   | (via Vercel /v1/cloud/worker)  v Push (via Vercel)
+-------------------------------------------------------------------+
|                      4. ANTIGRAVITY IDE / MACOS                   |
|  alone_antigravity_cloud_daemon.py (Persistent Worker)            |
|  AntigravityBridge · ProcessManager (agy v1.5.16 stream-json)     |
|  SessionManager · WorkspaceManager · PermissionManager            |
|  IdeTranscriptWatcher · VerificationRunner                        |
+-------------------------------------------------------------------+
```

## 2. Flow A: Android → Antigravity (Command Delivery)

1. User submits voice/text command in `AloneDigitalAssistantController`.
2. Android sends `POST https://aloneengine.vercel.app/v1/cloud/tasks` with:
   - `Authorization: Bearer <supabase_access_token>`
   - `idempotency_key`, `device_id`, `workspace_id`, `goal`, `priority`
3. Vercel verifies Supabase JWT (`extract_supabase_user`), validates device ownership in `authorized_devices` and workspace authorization in `agent_workspaces`.
4. Vercel persists task (`CREATED` → `QUEUED`) in `automation_tasks` + `automation_task_plans` + `delivery_outbox` using `SUPABASE_SERVICE_ROLE_KEY`.
5. Persistent macOS daemon (`alone_antigravity_cloud_daemon.py`) polls `POST /v1/cloud/worker/claim` (signed with `WORKER_HMAC_SECRET`), atomically transitions `QUEUED` → `DISPATCHING` → `DELIVERED` → `ACCEPTED` → `RUNNING` with visibility timeout.
6. `AntigravityBridge` resumes/creates an `agy` session (`--input-format stream-json --output-format stream-json`) and executes in the authorized workspace.

## 3. Flow B: Antigravity → Android (Event Streaming & Recovery)

1. `AntigravityBridge` emits typed NDJSON events (`INIT`, `STEP_UPDATE`, `TOOL_CALL`, `APPROVAL_REQUIRED`, `RESULT`).
2. Daemon assigns monotonic `sequence_number` per `task_id` and posts batches to Vercel `POST /v1/cloud/worker/events` (and checkpoints to `POST /v1/cloud/worker/checkpoints`).
3. Vercel validates worker signature, persists to `automation_task_events` (`UNIQUE(task_id, sequence_number)` prevents duplicates), updates `automation_tasks.status`, and Supabase Realtime broadcasts to subscribed Android clients.
4. On completion, daemon runs verification (git diff, exit codes, build/test evidence) and calls `POST /v1/cloud/worker/complete`. Vercel transitions `VERIFYING` → `COMPLETED` (or `FAILED`) only if verification evidence passes.
5. If Android disconnects and reconnects, `AntigravityCloudClient` fetches missed events via `GET /v1/cloud/tasks/{task_id}?after_seq=<last_seq>` without re-executing the task.
