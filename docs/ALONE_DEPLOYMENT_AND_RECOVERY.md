# ALONE — Deployment, Configuration & Failure Recovery Guide

## 1. Required Environment Variables (Vercel & macOS Worker)

### Vercel (`BACKEND/alone_engine`)
- `SUPABASE_URL`: `https://rikhxcqwtnljurvrulyv.supabase.co`
- `SUPABASE_SERVICE_ROLE_KEY`: *(Server-only — never place in Android)*
- `SUPABASE_JWT_SECRET`: Supabase Project JWT Secret (used by `verify_supabase_jwt`)
- `ALONE_WORKER_HMAC_SECRET`: Shared 32+ byte random secret for macOS worker HMAC-SHA256 signing

### macOS Worker (`alone_antigravity_cloud_daemon.py`)
- `ALONE_VERCEL_URL`: `https://aloneengine.vercel.app`
- `ALONE_WORKER_HMAC_SECRET`: Must match Vercel
- `SUPABASE_URL` & `SUPABASE_SERVICE_ROLE_KEY`: For `IdeTranscriptWatcher` and fallback mode

### Android (`FRONTEND/ANDROID/alone`)
- Uses `SupabaseAuthManager.DEFAULT_ANON_KEY` (publishable) + authenticated user JWT only.
- **Zero** `service_role` keys in Android source.

## 2. Failure Recovery Playbook
1. **Android Disconnects Mid-Task:** On reconnect, `AntigravityCloudClient` queries `GET /v1/cloud/tasks/{task_id}?after_seq=<last_seq>` and retrieves missed events without re-executing the task.
2. **macOS Worker Restarts / Sleeps:** On startup, daemon heartbeats `POST /v1/cloud/worker/heartbeat`, receives unfinished tasks, inspects `automation_checkpoints`, and resumes only safe non-destructive stages.
3. **Duplicate Submissions:** `idempotency_key` (`UNIQUE(user_id, idempotency_key)`) guarantees at-most-once task creation.
4. **Duplicate Events:** `UNIQUE(task_id, sequence_number)` drops replayed events cleanly.
