-- ==============================================================================
-- ALONE — Supabase Cloud <-> Vercel <-> Antigravity Direct Execution Pipeline
-- Migration: 20261146_cloud_orchestration_pipeline.sql
-- Safely extends existing automation_* & authorized_devices tables without
-- breaking Mistral, Spark X, GitHub OAuth, or QR Device Pairing.
-- ==============================================================================

-- 1. Agent Connections (Antigravity IDE / macOS daemon registrations)
CREATE TABLE IF NOT EXISTS public.agent_connections (
    connection_id VARCHAR(128) PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    device_id TEXT NOT NULL,
    worker_id VARCHAR(64) NOT NULL,
    connection_status VARCHAR(32) NOT NULL DEFAULT 'DISCONNECTED'
        CHECK (connection_status IN ('DISCONNECTED', 'CONNECTING', 'AUTHENTICATING', 'CONNECTED', 'IDLE', 'BUSY', 'RECONNECTING', 'ERROR', 'REVOKED', 'ONLINE', 'OFFLINE')),
    last_heartbeat_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    supported_capabilities JSONB NOT NULL DEFAULT '[]'::jsonb,
    connected_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    disconnected_at TIMESTAMPTZ,
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb
);

CREATE INDEX IF NOT EXISTS idx_agent_connections_user ON public.agent_connections(user_id);
CREATE INDEX IF NOT EXISTS idx_agent_connections_status ON public.agent_connections(connection_status, last_heartbeat_at DESC);

-- 2. Agent Workspaces (Authorized local project directories)
CREATE TABLE IF NOT EXISTS public.agent_workspaces (
    workspace_id VARCHAR(128) PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    connection_id VARCHAR(128) REFERENCES public.agent_connections(connection_id) ON DELETE CASCADE,
    name VARCHAR(255) NOT NULL,
    root_path TEXT NOT NULL,
    repository_url TEXT,
    default_branch VARCHAR(128) NOT NULL DEFAULT 'main',
    is_authorized BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_agent_workspaces_user ON public.agent_workspaces(user_id);

-- 3. Agent Sessions (Persistent agy stream-json / ACP conversation sessions)
CREATE TABLE IF NOT EXISTS public.agent_sessions (
    session_id VARCHAR(128) PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    connection_id VARCHAR(128) REFERENCES public.agent_connections(connection_id) ON DELETE SET NULL,
    workspace_id VARCHAR(128) REFERENCES public.agent_workspaces(workspace_id) ON DELETE SET NULL,
    antigravity_conversation_id VARCHAR(128),
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE'
        CHECK (status IN ('ACTIVE', 'PAUSED', 'CLOSED')),
    last_active_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_agent_sessions_user ON public.agent_sessions(user_id);

-- 4. Extend existing public.automation_tasks with durable queue & pipeline fields
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='automation_tasks' AND column_name='device_id') THEN
        ALTER TABLE public.automation_tasks ADD COLUMN device_id TEXT;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='automation_tasks' AND column_name='connection_id') THEN
        ALTER TABLE public.automation_tasks ADD COLUMN connection_id VARCHAR(128);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='automation_tasks' AND column_name='workspace_id') THEN
        ALTER TABLE public.automation_tasks ADD COLUMN workspace_id VARCHAR(128);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='automation_tasks' AND column_name='agent_session_id') THEN
        ALTER TABLE public.automation_tasks ADD COLUMN agent_session_id VARCHAR(128);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='automation_tasks' AND column_name='priority') THEN
        ALTER TABLE public.automation_tasks ADD COLUMN priority INT NOT NULL DEFAULT 5;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='automation_tasks' AND column_name='idempotency_key') THEN
        ALTER TABLE public.automation_tasks ADD COLUMN idempotency_key VARCHAR(128);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='automation_tasks' AND column_name='retry_count') THEN
        ALTER TABLE public.automation_tasks ADD COLUMN retry_count INT NOT NULL DEFAULT 0;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='automation_tasks' AND column_name='max_retries') THEN
        ALTER TABLE public.automation_tasks ADD COLUMN max_retries INT NOT NULL DEFAULT 3;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='automation_tasks' AND column_name='visibility_timeout_at') THEN
        ALTER TABLE public.automation_tasks ADD COLUMN visibility_timeout_at TIMESTAMPTZ;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='automation_tasks' AND column_name='last_sequence_number') THEN
        ALTER TABLE public.automation_tasks ADD COLUMN last_sequence_number INT NOT NULL DEFAULT 0;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='automation_tasks' AND column_name='completed_at') THEN
        ALTER TABLE public.automation_tasks ADD COLUMN completed_at TIMESTAMPTZ;
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS idx_automation_tasks_user_idempotency
    ON public.automation_tasks(user_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_automation_tasks_queue_poll
    ON public.automation_tasks(status, priority DESC, created_at_ms ASC);

-- 5. Extend existing public.automation_task_events with sequence ordering & dedup
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='automation_task_events' AND column_name='sequence_number') THEN
        ALTER TABLE public.automation_task_events ADD COLUMN sequence_number INT;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='automation_task_events' AND column_name='processed_at') THEN
        ALTER TABLE public.automation_task_events ADD COLUMN processed_at TIMESTAMPTZ DEFAULT NOW();
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS idx_automation_events_task_seq
    ON public.automation_task_events(task_id, sequence_number)
    WHERE sequence_number IS NOT NULL;

-- 6. Extend existing public.automation_approvals with user scoping & expiration
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='automation_approvals' AND column_name='user_id') THEN
        ALTER TABLE public.automation_approvals ADD COLUMN user_id UUID REFERENCES auth.users(id) ON DELETE CASCADE;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='automation_approvals' AND column_name='expires_at') THEN
        ALTER TABLE public.automation_approvals ADD COLUMN expires_at TIMESTAMPTZ DEFAULT (NOW() + INTERVAL '15 minutes');
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='automation_approvals' AND column_name='policy_rule') THEN
        ALTER TABLE public.automation_approvals ADD COLUMN policy_rule VARCHAR(128);
    END IF;
END $$;

-- 7. Automation Artifacts
CREATE TABLE IF NOT EXISTS public.automation_artifacts (
    artifact_id VARCHAR(128) PRIMARY KEY,
    task_id VARCHAR(64) NOT NULL REFERENCES public.automation_tasks(task_id) ON DELETE CASCADE,
    user_id UUID REFERENCES auth.users(id) ON DELETE CASCADE,
    artifact_type VARCHAR(32) NOT NULL DEFAULT 'REPORT'
        CHECK (artifact_type IN ('DIFF', 'REPORT', 'FILE', 'LOG')),
    title VARCHAR(255) NOT NULL,
    file_path TEXT,
    content_summary TEXT,
    lines_added INT NOT NULL DEFAULT 0,
    lines_removed INT NOT NULL DEFAULT 0,
    checksum VARCHAR(128),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_automation_artifacts_task ON public.automation_artifacts(task_id);

-- 8. Automation Checkpoints (Resumability & Crash Recovery)
CREATE TABLE IF NOT EXISTS public.automation_checkpoints (
    checkpoint_id VARCHAR(128) PRIMARY KEY,
    task_id VARCHAR(64) NOT NULL REFERENCES public.automation_tasks(task_id) ON DELETE CASCADE,
    sequence_number INT NOT NULL,
    stage VARCHAR(64) NOT NULL,
    agent_session_id VARCHAR(128),
    state_snapshot JSONB NOT NULL DEFAULT '{}'::jsonb,
    is_resumable BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_automation_checkpoints_task ON public.automation_checkpoints(task_id, sequence_number DESC);

-- 9. Delivery Outbox (Durable command & notification dispatch)
CREATE TABLE IF NOT EXISTS public.delivery_outbox (
    outbox_id VARCHAR(128) PRIMARY KEY,
    task_id VARCHAR(64) NOT NULL REFERENCES public.automation_tasks(task_id) ON DELETE CASCADE,
    target VARCHAR(32) NOT NULL CHECK (target IN ('WORKER', 'ANDROID_REALTIME')),
    payload JSONB NOT NULL DEFAULT '{}'::jsonb,
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'DISPATCHED', 'FAILED', 'DEAD_LETTER')),
    attempts INT NOT NULL DEFAULT 0,
    next_retry_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    dispatched_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_delivery_outbox_pending ON public.delivery_outbox(status, next_retry_at);

-- 10. Harden Row Level Security (Remove wide-open 20261145 public policies)
ALTER TABLE public.agent_connections ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.agent_workspaces ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.agent_sessions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.automation_artifacts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.automation_checkpoints ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.delivery_outbox ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Allow select automation workers" ON public.automation_workers;
DROP POLICY IF EXISTS "Allow upsert automation workers" ON public.automation_workers;
DROP POLICY IF EXISTS "Universal insert automation tasks" ON public.automation_tasks;
DROP POLICY IF EXISTS "Universal access automation task events" ON public.automation_task_events;
DROP POLICY IF EXISTS "Universal access automation verification" ON public.automation_verification_reports;

-- Strict user-scoped SELECT policies for authenticated Android clients (service_role bypasses RLS on Vercel)
CREATE POLICY "Users read own agent_connections" ON public.agent_connections
    FOR SELECT TO authenticated USING (auth.uid() = user_id);

CREATE POLICY "Users read own agent_workspaces" ON public.agent_workspaces
    FOR SELECT TO authenticated USING (auth.uid() = user_id);

CREATE POLICY "Users read own agent_sessions" ON public.agent_sessions
    FOR SELECT TO authenticated USING (auth.uid() = user_id);

CREATE POLICY "Users read own automation_workers" ON public.automation_workers
    FOR SELECT TO authenticated USING (auth.uid() = user_id);

CREATE POLICY "Users read own automation_artifacts" ON public.automation_artifacts
    FOR SELECT TO authenticated USING (auth.uid() = user_id);

CREATE POLICY "Users read own automation_checkpoints" ON public.automation_checkpoints
    FOR SELECT TO authenticated USING (EXISTS (
        SELECT 1 FROM public.automation_tasks t
        WHERE t.task_id = automation_checkpoints.task_id AND t.user_id = auth.uid()
    ));

-- 11. Add new tables to Supabase Realtime publication
DO $$
BEGIN
    BEGIN ALTER PUBLICATION supabase_realtime ADD TABLE public.agent_connections; EXCEPTION WHEN duplicate_object THEN NULL; END;
    BEGIN ALTER PUBLICATION supabase_realtime ADD TABLE public.automation_approvals; EXCEPTION WHEN duplicate_object THEN NULL; END;
    BEGIN ALTER PUBLICATION supabase_realtime ADD TABLE public.automation_artifacts; EXCEPTION WHEN duplicate_object THEN NULL; END;
END $$;
