# ALONE — Phased Implementation Plan (`docs/ALONE_IMPLEMENTATION_PLAN.md`)

**Objective:** Implement the bidirectional `Android ↔ Supabase ↔ Vercel ↔ Antigravity` pipeline incrementally on top of the existing ALONE codebase, preserving all working Mistral, Spark X, GitHub OAuth, and QR pairing functionality.

---

## Phase 1 — Supabase Cloud Foundation (Migration `20261146`)
- Review and apply `supabase/migrations/20261146_cloud_orchestration_pipeline.sql`.
- Add `agent_connections`, `agent_workspaces`, `agent_sessions`, `automation_artifacts`, `automation_checkpoints`, `delivery_outbox`.
- Extend `automation_tasks`, `automation_task_events`, `automation_approvals`.
- Replace insecure `TO public USING (true)` policies from `20261145` with strict `auth.uid() = user_id` RLS policies.
- Add `automation_approvals`, `automation_artifacts`, `agent_connections` to `supabase_realtime`.

## Phase 2 — Vercel Cloud Orchestration (`BACKEND/alone_engine/`)
- Implement modular packages adapting to existing `BACKEND/alone_engine/` layout:
  - `cloud/`: `supabase_client.py` (service_role REST/RPC client), `queue_manager.py`, `outbox_manager.py`, `event_publisher.py`
  - `security/`: `device_auth.py` (strict Supabase JWT + `authorized_devices` check), `request_signing.py` (HMAC-SHA256 worker auth), `policy_engine.py`
  - `orchestration/`: `task_orchestrator.py`, `task_state_manager.py` (valid state machine transitions), `approval_manager.py`, `recovery_manager.py`
  - `integrations/antigravity/`: `connection_service.py`, `session_service.py`, `command_dispatcher.py`, `event_receiver.py`, `workspace_service.py`, `reconnect_manager.py`
  - `monitoring/`: `connection_health.py`, `execution_logs.py` (structured `request_id`, `task_id`, `event_id`, `connection_id`, `session_id`, `user_id`), `latency_metrics.py`
  - `api/v1/cloud_pipeline_routes.py`: Mounted in `api/index.py` at `/v1/cloud/*` (both user endpoints and signed worker endpoints).

## Phase 3 & 4 & 5 — Durable Delivery, Antigravity Daemon & Bidirectional Streaming
- Upgrade `alone_antigravity_cloud_daemon.py` to:
  - Register connection & authorized workspaces with Vercel (`POST /v1/cloud/worker/register`).
  - Heartbeat every 15s (`POST /v1/cloud/worker/heartbeat`).
  - Claim queued tasks with idempotency & visibility timeout (`POST /v1/cloud/worker/claim`).
  - Stream sequenced events (`sequence_number`) and checkpoints to Vercel (`POST /v1/cloud/worker/events`, `POST /v1/cloud/worker/checkpoints`).
  - Enforce `AntigravityPermissionManager` approval gates before destructive commands (`WAITING_FOR_APPROVAL`).
  - Recover pending tasks and sessions cleanly on restart without re-running completed destructive steps.

## Phase 6 & 7 & 8 & 9 — Android Integration, Approvals & Verification
- Remove hardcoded `service_role` keys from `AntigravityCloudClient.kt` and `AntigravityScreen.kt`.
- Route task submission, cancellation, approval resolution, and catch-up sync through Vercel `https://aloneengine.vercel.app/v1/cloud/*` using `SupabaseAuthManager` JWT.
- Keep `DEFAULT_ANON_KEY` + user JWT for Supabase Realtime / RLS-scoped reads.
- Wire approval dialog in `AloneNeuralCoreScreen.kt` for `WAITING_FOR_APPROVAL` tasks.
- Add Verification Engine (`automation/verification/verifier.py`) checking git diff, exit codes, and build/test evidence before `COMPLETED`.

## Phase 10 — Automated Tests & Round-Trip Acceptance Verification
- Create `BACKEND/alone_engine/tests/test_cloud_pipeline.py` covering:
  - Auth (valid/invalid JWT, unauthorized device/workspace)
  - Command delivery & idempotency (duplicate `idempotency_key`, offline worker, retry)
  - Event handling (sequence ordering, duplicate `sequence_number`, invalid HMAC signature)
  - Recovery (disconnect/reconnect catch-up, checkpoint restoration)
  - Verification & security (cross-user isolation, approval bypass prevention)
- Execute `pytest` and Android unit tests/APK build, plus live end-to-end round-trip test.
