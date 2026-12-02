-- ============================================================================
-- ALONE Universal GitHub Control Engine (UGCE) Enterprise Schema
-- Migration: 20261131_ugce_control_engine_tables.sql
-- Description: Creates 10 core tables supporting UGCE state machine, recovery,
--              knowledge graph, ephemeral workers, approvals, and security audit.
-- ============================================================================

-- 1. Main Task Execution Records
CREATE TABLE IF NOT EXISTS public.ugce_tasks (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    goal TEXT NOT NULL,
    task_type TEXT NOT NULL DEFAULT 'GENERAL',
    repository_target TEXT,
    affected_repositories JSONB NOT NULL DEFAULT '[]'::jsonb,
    status TEXT NOT NULL DEFAULT 'CREATED',
    risk_level TEXT NOT NULL DEFAULT 'LOW',
    requires_approval BOOLEAN NOT NULL DEFAULT false,
    approval_status TEXT NOT NULL DEFAULT 'NOT_REQUIRED',
    current_step_index INT NOT NULL DEFAULT 0,
    total_steps INT NOT NULL DEFAULT 0,
    result JSONB NOT NULL DEFAULT '{}'::jsonb,
    error_details JSONB,
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    completed_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_ugce_tasks_user_status ON public.ugce_tasks(user_id, status);
CREATE INDEX IF NOT EXISTS idx_ugce_tasks_created_at ON public.ugce_tasks(created_at DESC);

-- 2. DAG Step Definitions & Execution Progress
CREATE TABLE IF NOT EXISTS public.ugce_task_steps (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    task_id UUID NOT NULL REFERENCES public.ugce_tasks(id) ON DELETE CASCADE,
    step_index INT NOT NULL,
    engine_id TEXT NOT NULL,
    name TEXT NOT NULL,
    action TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'PENDING',
    inputs JSONB NOT NULL DEFAULT '{}'::jsonb,
    outputs JSONB NOT NULL DEFAULT '{}'::jsonb,
    attempt_count INT NOT NULL DEFAULT 0,
    max_attempts INT NOT NULL DEFAULT 3,
    error_message TEXT,
    started_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_ugce_steps_task_idx ON public.ugce_task_steps(task_id, step_index);

-- 3. Resumable Checkpoints for Interrupted Workflows
CREATE TABLE IF NOT EXISTS public.ugce_task_checkpoints (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    task_id UUID NOT NULL REFERENCES public.ugce_tasks(id) ON DELETE CASCADE,
    step_index INT NOT NULL,
    repository_name TEXT NOT NULL,
    branch_name TEXT NOT NULL,
    commit_sha TEXT NOT NULL,
    state_snapshot JSONB NOT NULL DEFAULT '{}'::jsonb,
    is_verified BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_ugce_checkpoints_task ON public.ugce_task_checkpoints(task_id, step_index DESC);

-- 4. Real-time Streaming & Historical Logs
CREATE TABLE IF NOT EXISTS public.ugce_execution_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    task_id UUID NOT NULL REFERENCES public.ugce_tasks(id) ON DELETE CASCADE,
    step_id UUID REFERENCES public.ugce_task_steps(id) ON DELETE CASCADE,
    worker_id TEXT,
    log_level TEXT NOT NULL DEFAULT 'INFO',
    source_engine TEXT NOT NULL,
    message TEXT NOT NULL,
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    timestamp TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_ugce_logs_task_time ON public.ugce_execution_logs(task_id, timestamp ASC);

-- 5. User Authorization & Security Approval Requests
CREATE TABLE IF NOT EXISTS public.ugce_approvals (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    task_id UUID NOT NULL REFERENCES public.ugce_tasks(id) ON DELETE CASCADE,
    user_id TEXT NOT NULL,
    action_type TEXT NOT NULL,
    risk_level TEXT NOT NULL,
    affected_resource TEXT NOT NULL,
    description TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'PENDING',
    decision_note TEXT,
    decided_at TIMESTAMPTZ,
    expires_at TIMESTAMPTZ NOT NULL DEFAULT (NOW() + INTERVAL '24 hours'),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_ugce_approvals_user_status ON public.ugce_approvals(user_id, status);

-- 6. Commit-Aware Repository Metadata Index
CREATE TABLE IF NOT EXISTS public.ugce_repository_indexes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    repository_full_name TEXT NOT NULL,
    commit_sha TEXT NOT NULL,
    default_branch TEXT NOT NULL DEFAULT 'main',
    detected_languages JSONB NOT NULL DEFAULT '[]'::jsonb,
    detected_frameworks JSONB NOT NULL DEFAULT '[]'::jsonb,
    build_systems JSONB NOT NULL DEFAULT '[]'::jsonb,
    total_files INT NOT NULL DEFAULT 0,
    total_source_files INT NOT NULL DEFAULT 0,
    index_version TEXT NOT NULL DEFAULT '1.0.0',
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    scanned_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_ugce_repo_user_sha UNIQUE (user_id, repository_full_name, commit_sha)
);

CREATE INDEX IF NOT EXISTS idx_ugce_repo_idx_user ON public.ugce_repository_indexes(user_id, repository_full_name);

-- 7. Repository Knowledge Nodes (AST Entities)
CREATE TABLE IF NOT EXISTS public.ugce_knowledge_nodes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    repository_index_id UUID NOT NULL REFERENCES public.ugce_repository_indexes(id) ON DELETE CASCADE,
    user_id TEXT NOT NULL,
    repository_full_name TEXT NOT NULL,
    node_type TEXT NOT NULL,
    name TEXT NOT NULL,
    file_path TEXT NOT NULL,
    symbol_signature TEXT,
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_ugce_knodes_index_type ON public.ugce_knowledge_nodes(repository_index_id, node_type);
CREATE INDEX IF NOT EXISTS idx_ugce_knodes_name ON public.ugce_knowledge_nodes(name);

-- 8. Repository Knowledge Edges (Entity Relationships)
CREATE TABLE IF NOT EXISTS public.ugce_knowledge_edges (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    repository_index_id UUID NOT NULL REFERENCES public.ugce_repository_indexes(id) ON DELETE CASCADE,
    source_node_id UUID NOT NULL REFERENCES public.ugce_knowledge_nodes(id) ON DELETE CASCADE,
    target_node_id UUID NOT NULL REFERENCES public.ugce_knowledge_nodes(id) ON DELETE CASCADE,
    relation_type TEXT NOT NULL,
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_ugce_kedges_index_src ON public.ugce_knowledge_edges(repository_index_id, source_node_id);
CREATE INDEX IF NOT EXISTS idx_ugce_kedges_rel ON public.ugce_knowledge_edges(relation_type);

-- 9. Ephemeral Cloud Worker Sessions
CREATE TABLE IF NOT EXISTS public.ugce_worker_sessions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    task_id UUID NOT NULL REFERENCES public.ugce_tasks(id) ON DELETE CASCADE,
    worker_type TEXT NOT NULL DEFAULT 'EPHEMERAL_CONTAINER',
    status TEXT NOT NULL DEFAULT 'PROVISIONED',
    cpu_quota TEXT DEFAULT '1 core',
    memory_quota_mb INT DEFAULT 512,
    timeout_seconds INT DEFAULT 300,
    exit_code INT,
    started_at TIMESTAMPTZ,
    terminated_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_ugce_workers_task ON public.ugce_worker_sessions(task_id, status);

-- 10. Immutable Security Audit Trail
CREATE TABLE IF NOT EXISTS public.ugce_audit_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    task_id UUID REFERENCES public.ugce_tasks(id) ON DELETE SET NULL,
    user_id TEXT NOT NULL,
    operation_name TEXT NOT NULL,
    repository_full_name TEXT,
    risk_level TEXT NOT NULL,
    decision TEXT NOT NULL,
    actor_type TEXT NOT NULL DEFAULT 'AI_AGENT',
    details JSONB NOT NULL DEFAULT '{}'::jsonb,
    verification_signature TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_ugce_audit_user_time ON public.ugce_audit_events(user_id, created_at DESC);

-- Enable Row Level Security (RLS) on all 10 tables
ALTER TABLE public.ugce_tasks ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.ugce_task_steps ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.ugce_task_checkpoints ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.ugce_execution_logs ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.ugce_approvals ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.ugce_repository_indexes ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.ugce_knowledge_nodes ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.ugce_knowledge_edges ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.ugce_worker_sessions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.ugce_audit_events ENABLE ROW LEVEL SECURITY;

-- Service Role Full Access Policies
CREATE POLICY service_role_all_ugce_tasks ON public.ugce_tasks FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY service_role_all_ugce_steps ON public.ugce_task_steps FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY service_role_all_ugce_checkpoints ON public.ugce_task_checkpoints FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY service_role_all_ugce_logs ON public.ugce_execution_logs FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY service_role_all_ugce_approvals ON public.ugce_approvals FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY service_role_all_ugce_repo_idx ON public.ugce_repository_indexes FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY service_role_all_ugce_nodes ON public.ugce_knowledge_nodes FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY service_role_all_ugce_edges ON public.ugce_knowledge_edges FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY service_role_all_ugce_workers ON public.ugce_worker_sessions FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY service_role_all_ugce_audit ON public.ugce_audit_events FOR ALL TO service_role USING (true) WITH CHECK (true);

-- Authenticated User Tenant-Isolation Policies
CREATE POLICY user_read_ugce_tasks ON public.ugce_tasks FOR SELECT TO authenticated USING (auth.uid()::text = user_id);
CREATE POLICY user_write_ugce_tasks ON public.ugce_tasks FOR INSERT TO authenticated WITH CHECK (auth.uid()::text = user_id);
CREATE POLICY user_update_ugce_tasks ON public.ugce_tasks FOR UPDATE TO authenticated USING (auth.uid()::text = user_id);

CREATE POLICY user_read_ugce_steps ON public.ugce_task_steps FOR SELECT TO authenticated USING (
    EXISTS (SELECT 1 FROM public.ugce_tasks t WHERE t.id = task_id AND t.user_id = auth.uid()::text)
);

CREATE POLICY user_read_ugce_checkpoints ON public.ugce_task_checkpoints FOR SELECT TO authenticated USING (
    EXISTS (SELECT 1 FROM public.ugce_tasks t WHERE t.id = task_id AND t.user_id = auth.uid()::text)
);

CREATE POLICY user_read_ugce_logs ON public.ugce_execution_logs FOR SELECT TO authenticated USING (
    EXISTS (SELECT 1 FROM public.ugce_tasks t WHERE t.id = task_id AND t.user_id = auth.uid()::text)
);

CREATE POLICY user_read_ugce_approvals ON public.ugce_approvals FOR SELECT TO authenticated USING (auth.uid()::text = user_id);
CREATE POLICY user_update_ugce_approvals ON public.ugce_approvals FOR UPDATE TO authenticated USING (auth.uid()::text = user_id);

CREATE POLICY user_read_ugce_repo_idx ON public.ugce_repository_indexes FOR SELECT TO authenticated USING (auth.uid()::text = user_id);
CREATE POLICY user_read_ugce_nodes ON public.ugce_knowledge_nodes FOR SELECT TO authenticated USING (auth.uid()::text = user_id);
CREATE POLICY user_read_ugce_edges ON public.ugce_knowledge_edges FOR SELECT TO authenticated USING (
    EXISTS (SELECT 1 FROM public.ugce_repository_indexes idx WHERE idx.id = repository_index_id AND idx.user_id = auth.uid()::text)
);
CREATE POLICY user_read_ugce_audit ON public.ugce_audit_events FOR SELECT TO authenticated USING (auth.uid()::text = user_id);

