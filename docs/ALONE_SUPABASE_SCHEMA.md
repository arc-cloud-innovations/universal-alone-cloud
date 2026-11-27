# ALONE — Supabase Cloud Schema (`docs/ALONE_SUPABASE_SCHEMA.md`)

**Migration Strategy:** Reuse existing `authorized_devices` (`20261028`), `automation_projects`, `automation_tasks`, `automation_task_plans`, `automation_task_events`, `automation_approvals`, `automation_verification_reports` (`20261141`), and `automation_workers` (`20261145`). Extend safely via version-controlled migration `20261146_cloud_orchestration_pipeline.sql`.

---

## 1. Existing Tables Reused & Extended

| Table | Role | Extensions in `20261146` |
|---|---|---|
| `authorized_devices` | `device_connections` equivalent (Android & macOS device registry + QR pairing) | Reused as-is; referenced by `agent_connections` & `automation_tasks` |
| `automation_projects` | Workspace/project metadata | Reused; linked with `agent_workspaces` |
| `automation_tasks` | Durable task & command queue | Add `device_id`, `connection_id`, `workspace_id`, `agent_session_id`, `priority`, `idempotency_key` (`UNIQUE(user_id, idempotency_key)`), `retry_count`, `max_retries`, `visibility_timeout_at`, `last_sequence_number`, `completed_at` |
| `automation_task_events` | Ordered event log (`automation_events`) | Add `sequence_number INT`, `processed_at TIMESTAMPTZ`, `UNIQUE(task_id, sequence_number)` |
| `automation_approvals` | Task-scoped human approvals | Add `user_id`, `expires_at`, `policy_rule` |
| `automation_task_plans` | Persisted execution plans | Reused; populated by Vercel/Android |
| `automation_verification_reports` | Build/test/diff verification evidence | Reused |
| `automation_workers` | Legacy worker heartbeat table | Kept for backward compatibility; mirrored from `agent_connections` |

---

## 2. New Tables Added in `20261146`

1. **`public.agent_connections`**:
   - `connection_id` (PK), `user_id` (FK `auth.users`), `device_id`, `worker_id`, `connection_status` (`ONLINE`, `BUSY`, `OFFLINE`, `RECONNECTING`), `last_heartbeat_at`, `supported_capabilities` (JSONB), `connected_at`, `disconnected_at`, `metadata` (JSONB).
2. **`public.agent_workspaces`**:
   - `workspace_id` (PK), `user_id` (FK `auth.users`), `connection_id` (FK `agent_connections`), `name`, `root_path`, `repository_url`, `default_branch`, `is_authorized`, `created_at`, `updated_at`.
3. **`public.agent_sessions`**:
   - `session_id` (PK), `user_id` (FK `auth.users`), `connection_id`, `workspace_id`, `antigravity_conversation_id`, `status` (`ACTIVE`, `PAUSED`, `CLOSED`), `last_active_at`, `created_at`.
4. **`public.automation_artifacts`**:
   - `artifact_id` (PK), `task_id` (FK `automation_tasks`), `user_id`, `artifact_type` (`DIFF`, `REPORT`, `FILE`, `LOG`), `title`, `file_path`, `content_summary`, `lines_added`, `lines_removed`, `checksum`, `created_at`.
5. **`public.automation_checkpoints`**:
   - `checkpoint_id` (PK), `task_id` (FK `automation_tasks`), `sequence_number`, `stage`, `agent_session_id`, `state_snapshot` (JSONB), `is_resumable` (BOOLEAN), `created_at`.
6. **`public.delivery_outbox`**:
   - `outbox_id` (PK), `task_id` (FK `automation_tasks`), `target` (`WORKER`, `ANDROID_REALTIME`), `payload` (JSONB), `status` (`PENDING`, `DISPATCHED`, `FAILED`, `DEAD_LETTER`), `attempts`, `next_retry_at`, `created_at`, `dispatched_at`.

---

## 3. Security & RLS Hardening

- Drop all `USING (true) WITH CHECK (true) TO public` policies created by `20261145`.
- Enforce `auth.uid() = user_id` on `SELECT` for `authenticated` users across all user-scoped tables.
- Restrict mutations (`INSERT`, `UPDATE`, `DELETE`) on `agent_connections`, `automation_tasks` state transitions, `automation_task_events`, `automation_checkpoints`, `automation_artifacts`, and `delivery_outbox` to `service_role` (Vercel backend) so Android cannot spoof `user_id` or forge task verification.
