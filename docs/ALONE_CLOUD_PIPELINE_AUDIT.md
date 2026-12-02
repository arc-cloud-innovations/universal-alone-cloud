# ALONE — Cloud Pipeline Audit (`docs/ALONE_CLOUD_PIPELINE_AUDIT.md`)

**Date:** 2026-11-25  
**Scope:** Phase 0 Complete Existing Project Audit (Android, Vercel Backend, Supabase Cloud, Antigravity IDE/CLI)  
**Target Pipeline:** `ALONE Android → Supabase Cloud → Vercel Backend → Antigravity IDE → Vercel Backend → Supabase Cloud → ALONE Android`

---

## 1. Existing Architecture & Real Request/Response Flow

Currently, the ALONE project has **two disconnected execution paths** that partially overlap:

1. **Direct Supabase Path (Active on Android Assistant):**
   - `AloneDigitalAssistantController.kt` → `AntigravityCloudClient.kt` directly `POST`s to `https://rikhxcqwtnljurvrulyv.supabase.co/rest/v1/automation_tasks` using a **hardcoded `service_role` JWT**.
   - `alone_antigravity_cloud_daemon.py` on macOS polls `automation_tasks` every `2.0s` (with `service_role` key), claims tasks, runs `AntigravityBridge.execute_task_stream()` (`agy --input-format stream-json --output-format stream-json`), and writes events to `automation_task_events`.
   - Android polls `automation_task_events` every `1.5s` (`streamTaskProgress()`) and `AntigravityTaskCompletionWatcher` polls `automation_tasks` every `1.5s`.
   - **Vercel (`aloneengine.vercel.app`) is completely bypassed** in this path.

2. **Vercel FastAPI Path (`BACKEND/alone_engine/api/index.py`):**
   - Deployed on Vercel via `BACKEND/alone_engine/vercel.json` (`@vercel/python` → `api/index.py`, FastAPI v3.5.0).
   - Mounts `/v1/automation` (`automation/api/automation_routes.py`), `/integrations/github/*`, `/api/v1/rag/*`, `/api/v1/models`, and `/nexus/v1/*`.
   - **Critical Runtime Gap:** `/v1/automation/tasks` calls `AutomationTaskManager` (`automation/orchestrator/task_manager.py`), which stores tasks **in-memory (`self._tasks = {}`)** and spawns `asyncio.create_task(task_manager.execute_task(...))` inside a short-lived Vercel serverless function—meaning state is lost across invocations and local macOS files are unreachable from Vercel.

---

## 2. Existing Implementation Status & Reusable Components

| Layer | Existing Component | Status | Reusable? |
|---|---|---|---|
| **Android Auth** | `SupabaseAuthManager.kt` | Working (Google/GitHub OAuth, PKCE, `DEFAULT_ANON_KEY`, stores `access_token` / `refresh_token`) | **Yes** (reuse JWT for Vercel calls) |
| **Android Gateway** | `AloneGateway.kt`, `AloneDigitalAssistantController.kt` | Working (voice/chat routing, execution plan generation, Jarvis TTS synthesis) | **Yes** |
| **Android Cloud** | `AntigravityCloudClient.kt`, `AntigravityTaskCompletionWatcher.kt` | Working against Supabase REST, but uses `service_role` key & polling | **Yes** (refactor to call Vercel + Supabase Realtime/Anon+JWT) |
| **Android Pairing** | `nexus/ui/DeviceConnectScreen.kt`, `NexusQrScannerScreen.kt`, `StoneNexusClient.kt` | Working QR pairing & device enrollment | **Yes** (preserve intact) |
| **Android UI** | `AloneNeuralCoreScreen.kt`, `AntigravityScreen.kt`, `AntigravityAgentChatScreen.kt`, `AutomationScreen.kt` | Working | **Yes** (remove hardcoded `service_role` from `AntigravityScreen.kt`) |
| **Vercel API** | `BACKEND/alone_engine/api/index.py`, `extract_supabase_user()`, `call_supabase_rpc()` | Working FastAPI entrypoint with PyJWT extraction & CORS | **Yes** (extend with cloud orchestration routes) |
| **Vercel GitHub** | `integrations/github/` (`router.py`, `config.py`, `authorization_service.py`) | Working GitHub OAuth & repo access | **Yes** (preserve intact) |
| **macOS Bridge** | `automation/mac_bridge/` (`antigravity_bridge.py`, `antigravity_process_manager.py`, `antigravity_session_manager.py`, `antigravity_stream_parser.py`, `antigravity_workspace_manager.py`, `antigravity_permission_manager.py`, `antigravity_health_monitor.py`) | Working `agy` v1.5.16 `stream-json` wrapper + workspace sandbox + permission rules | **Yes** (core execution engine) |
| **macOS Daemon** | `alone_antigravity_cloud_daemon.py` | Working persistent worker + `IdeTranscriptWatcher` | **Yes** (upgrade to register/poll/report via Vercel + checkpoints) |
| **Supabase Schema** | `authorized_devices`, `device_enrollment_requests`, `device_audit_logs` (`20261028`), `automation_projects`, `automation_tasks`, `automation_task_plans`, `automation_task_events`, `automation_approvals`, `automation_verification_reports` (`20261141`), `automation_workers` (`20261145`) | Tables exist and `automation_*` are in `supabase_realtime` publication | **Yes** (extend safely; do not duplicate) |

---

## 3. Critical Security Issues Found

1. **CRITICAL — Hardcoded `service_role` JWT in Android APK:**
   - `AntigravityCloudClient.kt:31` (`API_KEY`) and `AntigravityScreen.kt:58` (`apiKey`) embed the Supabase `service_role` key directly in client Kotlin code, bypassing all RLS policies.
2. **CRITICAL — Wide-Open Public RLS Policies (`20261145`):**
   - `20261145_antigravity_supabase_cloud_bridge.sql` created `USING (true) WITH CHECK (true) TO public` policies on `automation_workers`, `automation_tasks`, `automation_task_events`, and `automation_verification_reports`, allowing unauthenticated/cross-user reads and writes.
   - `20261141` also allows `OR user_id IS NULL` in `automation_tasks` RLS.
3. **HIGH — Unverified JWT Fallback in Vercel (`api/index.py:219`):**
   - `extract_supabase_user()` falls back to `jwt.decode(token, options={"verify_signature": False})` when `SUPABASE_JWT_SECRET` is unset, and `call_supabase_rpc()` uses `SUPABASE_ANON_KEY` instead of `SUPABASE_SERVICE_ROLE_KEY`.
4. **HIGH — `--dangerously-skip-permissions` on macOS (`antigravity_process_manager.py:102`):**
   - `AntigravityPermissionManager` defines `APPROVAL_REQUIRED_ACTIONS`, but `AntigravityProcessManager` launches `agy` with `--dangerously-skip-permissions` without gating destructive actions through `automation_approvals`.

---

## 4. Missing Capabilities & Performance Bottlenecks

- **Vercel Orchestration Gap:** Vercel has no `/v1/cloud/*` endpoints for authenticated task submission, idempotency, worker registration, command dispatch/claim, event ingestion, or approval resolution.
- **No Durable Queue / Idempotency / Retry Semantics:** `automation_tasks` lacks `idempotency_key`, `priority`, `retry_count`, `max_retries`, `visibility_timeout_at`, `connection_id`, `workspace_id`, `agent_session_id`, and `delivery_outbox`.
- **No Event Sequencing / Deduplication:** `automation_task_events` lacks `sequence_number` (`UNIQUE(task_id, sequence_number)`) and `processed_at`, risking out-of-order or duplicate events on reconnect.
- **No Checkpoints or Artifacts Table:** No `automation_checkpoints` or `automation_artifacts` tables in Supabase; recovery after macOS sleep/restart cannot resume safely.
- **Polling Overhead:** Android polls Supabase REST every `1.5s` instead of subscribing to Supabase Realtime (`supabase_realtime`) with REST catch-up on reconnect.
- **Empty Security/Verification Packages:** `BACKEND/alone_engine/automation/security/` and `verification/` directories exist but are empty (`0` files).
- **Empty `automation_task_plans` Usage:** `automation_task_plans` exists in Supabase (`20261141`), yet Android generates plans locally in `AloneDigitalAssistantController.kt` without persisting them to Supabase.

---

## 5. Recommended Changes

1. **Remove `service_role` keys from Android** (`AntigravityCloudClient.kt`, `AntigravityScreen.kt`); route all Android writes/orchestration through **Vercel (`https://aloneengine.vercel.app`)** with the user's Supabase JWT, and use `DEFAULT_ANON_KEY` + user JWT only for Supabase Realtime/SELECTs under strict RLS.
2. **Tighten Supabase RLS** (`user_id = auth.uid()` + device ownership via `authorized_devices`) and extend existing `automation_*` + `authorized_devices` tables with `agent_connections`, `agent_workspaces`, `agent_sessions`, `automation_artifacts`, `automation_checkpoints`, `delivery_outbox`, and queue/sequence columns.
3. **Implement Vercel Cloud Orchestration** (`integrations/antigravity/`, `cloud/`, `orchestration/`, `security/`, `monitoring/`) mounted in `api/index.py`, using `SUPABASE_SERVICE_ROLE_KEY` exclusively on Vercel.
4. **Upgrade macOS Daemon (`alone_antigravity_cloud_daemon.py`)** to register/heartbeat/claim/report events & checkpoints through Vercel's authenticated worker endpoints (with HMAC/worker-token signing) and enforce `AntigravityPermissionManager` approval gates.
5. **Add Automated Tests & End-to-End Disconnect/Reconnect Verification** without disturbing existing Mistral, Spark X, GitHub OAuth, or QR pairing features.
