-- =============================================================================
-- ALONE — Neural Memory, Intelligence Database & Cloud Task Infrastructure
-- Migration: 20261114_alone_intelligence_and_cloud_tasks.sql
-- Enables persistent memory, long-term operational knowledge, strategy versions,
-- verified task experiences, and decoupled cloud automation execution.
-- =============================================================================

-- Enable pgvector if available
CREATE EXTENSION IF NOT EXISTS vector;

-- -----------------------------------------------------------------------------
-- 1. CLOUD TASK & EXECUTION INFRASTRUCTURE
-- -----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS public.github_cloud_tasks (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    task_type TEXT NOT NULL DEFAULT 'github_automation',
    task_description TEXT NOT NULL,
    category TEXT NOT NULL DEFAULT 'repository_analysis',
    target_repository TEXT,
    installation_id BIGINT,
    execution_plan JSONB DEFAULT '[]'::jsonb,
    required_integrations JSONB DEFAULT '["github"]'::jsonb,
    required_permissions JSONB DEFAULT '[]'::jsonb,
    approval_state TEXT NOT NULL DEFAULT 'NOT_REQUIRED', -- NOT_REQUIRED, WAITING_FOR_APPROVAL, APPROVED, REJECTED, EXPIRED
    status TEXT NOT NULL DEFAULT 'RECEIVED', -- RECEIVED, AUTHENTICATING, ANALYZING, PLANNING, WAITING_FOR_APPROVAL, QUEUED, RUNNING, VERIFYING, COMPLETED, FAILED, BLOCKED, CANCELLED, RESPONSE_DELIVERED
    progress_percent INT DEFAULT 0,
    current_step TEXT,
    worker_assignment TEXT,
    retry_count INT DEFAULT 0,
    max_retries INT DEFAULT 3,
    checkpoints JSONB DEFAULT '[]'::jsonb,
    result_summary JSONB DEFAULT '{}'::jsonb,
    error_details TEXT,
    verification_status TEXT DEFAULT 'UNVERIFIED', -- UNVERIFIED, VERIFIED, FAILED
    routing_target TEXT DEFAULT 'CLOUD', -- CLOUD, ANDROID, MACOS, HYBRID
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    started_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.github_task_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    task_id UUID NOT NULL REFERENCES public.github_cloud_tasks(id) ON DELETE CASCADE,
    log_level TEXT NOT NULL DEFAULT 'info',
    step_name TEXT,
    message TEXT NOT NULL,
    metadata JSONB DEFAULT '{}'::jsonb,
    timestamp TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.github_task_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    task_id UUID NOT NULL REFERENCES public.github_cloud_tasks(id) ON DELETE CASCADE,
    user_id TEXT NOT NULL,
    event_type TEXT NOT NULL, -- TASK_CREATED, TASK_ACCEPTED, TASK_ANALYZING, TASK_PLANNED, TASK_WAITING_FOR_APPROVAL, TASK_APPROVED, TASK_QUEUED, TASK_STARTED, TASK_PROGRESS, TASK_RETRYING, TASK_VERIFYING, TASK_COMPLETED, TASK_FAILED, TASK_BLOCKED, TASK_CANCELLED, RESPONSE_READY
    status TEXT NOT NULL,
    message TEXT NOT NULL,
    payload JSONB DEFAULT '{}'::jsonb,
    timestamp TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.github_task_approvals (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    task_id UUID NOT NULL REFERENCES public.github_cloud_tasks(id) ON DELETE CASCADE,
    user_id TEXT NOT NULL,
    action_name TEXT NOT NULL,
    target_repository TEXT NOT NULL,
    operation_scope TEXT NOT NULL,
    risk_level TEXT NOT NULL DEFAULT 'HIGH', -- LOW, MEDIUM, HIGH, CRITICAL
    planned_changes JSONB DEFAULT '{}'::jsonb,
    approval_status TEXT NOT NULL DEFAULT 'PENDING', -- PENDING, APPROVED, REJECTED, EXPIRED
    reason TEXT,
    expires_at TIMESTAMPTZ NOT NULL,
    decided_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.github_task_results (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    task_id UUID NOT NULL REFERENCES public.github_cloud_tasks(id) ON DELETE CASCADE,
    user_id TEXT NOT NULL,
    status TEXT NOT NULL, -- COMPLETED, PARTIALLY_COMPLETED, FAILED, BLOCKED, CANCELLED
    user_summary TEXT NOT NULL,
    voice_response TEXT,
    actions_performed JSONB DEFAULT '[]'::jsonb,
    repositories_affected JSONB DEFAULT '[]'::jsonb,
    files_affected JSONB DEFAULT '[]'::jsonb,
    verification_evidence JSONB DEFAULT '{}'::jsonb,
    github_links JSONB DEFAULT '[]'::jsonb,
    error_explanation TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.github_task_checkpoints (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    task_id UUID NOT NULL REFERENCES public.github_cloud_tasks(id) ON DELETE CASCADE,
    step_number INT NOT NULL,
    step_name TEXT NOT NULL,
    state_data JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.github_task_verifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    task_id UUID NOT NULL REFERENCES public.github_cloud_tasks(id) ON DELETE CASCADE,
    verification_type TEXT NOT NULL, -- GITHUB_API_CHECK, COMMIT_EXISTS, PR_ACTIVE, FILE_VERIFIED
    expected JSONB DEFAULT '{}'::jsonb,
    actual JSONB DEFAULT '{}'::jsonb,
    is_verified BOOLEAN NOT NULL DEFAULT FALSE,
    evidence TEXT NOT NULL,
    verified_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- -----------------------------------------------------------------------------
-- 2. USER MEMORY SYSTEM
-- -----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS public.alone_user_memory_profiles (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL UNIQUE,
    preferred_name TEXT,
    preferred_language TEXT DEFAULT 'en',
    technical_level TEXT DEFAULT 'advanced',
    working_patterns JSONB DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.alone_memory_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    category TEXT NOT NULL, -- PERSONAL_CONTEXT, PREFERENCES, INSTRUCTIONS, KNOWLEDGE, CONVERSATION, TASK_HISTORY, WORKFLOW, PROJECT_CONTEXT, DEVICE_CONTEXT, SYSTEM_CONTEXT
    key TEXT,
    fact TEXT NOT NULL,
    confidence FLOAT DEFAULT 1.0,
    source TEXT DEFAULT 'USER_COMMAND', -- USER_COMMAND, CONVERSATION, VERIFIED_TASK, SYSTEM
    is_approved BOOLEAN DEFAULT TRUE,
    tags TEXT[] DEFAULT ARRAY[]::TEXT[],
    metadata JSONB DEFAULT '{}'::jsonb,
    last_accessed_at TIMESTAMPTZ DEFAULT NOW(),
    expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.alone_memory_embeddings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    memory_id UUID NOT NULL REFERENCES public.alone_memory_items(id) ON DELETE CASCADE,
    user_id TEXT NOT NULL,
    model_name TEXT NOT NULL DEFAULT 'stone-embed-1',
    vector_dims INT NOT NULL DEFAULT 1536,
    embedding_text TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- -----------------------------------------------------------------------------
-- 3. KNOWLEDGE AND RESEARCH DATABASE
-- -----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS public.alone_knowledge_sources (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT,
    source_type TEXT NOT NULL, -- GITHUB_REPO, WEB_DOCUMENT, RESEARCH_PAPER, SYSTEM_DOC
    title TEXT NOT NULL,
    source_url TEXT,
    author TEXT,
    reliability_score FLOAT DEFAULT 1.0,
    metadata JSONB DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.alone_knowledge_documents (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    source_id UUID REFERENCES public.alone_knowledge_sources(id) ON DELETE SET NULL,
    user_id TEXT,
    title TEXT NOT NULL,
    summary TEXT,
    content TEXT NOT NULL,
    category TEXT DEFAULT 'technical',
    version INT DEFAULT 1,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.alone_knowledge_chunks (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    document_id UUID NOT NULL REFERENCES public.alone_knowledge_documents(id) ON DELETE CASCADE,
    chunk_index INT NOT NULL,
    chunk_text TEXT NOT NULL,
    metadata JSONB DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- -----------------------------------------------------------------------------
-- 4. NEURAL STRATEGY DATABASE (Versioned Planning & Execution Patterns)
-- -----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS public.alone_strategy_library (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    strategy_name TEXT NOT NULL UNIQUE,
    strategy_slug TEXT NOT NULL UNIQUE,
    description TEXT NOT NULL,
    problem_category TEXT NOT NULL, -- GITHUB_ANALYSIS, CODE_REFACTOR, BUG_FIX, PR_GENERATION, DEEP_RESEARCH
    applicable_conditions JSONB DEFAULT '{}'::jsonb,
    required_capabilities TEXT[] DEFAULT ARRAY[]::TEXT[],
    risk_level TEXT NOT NULL DEFAULT 'LOW', -- LOW, MEDIUM, HIGH, CRITICAL
    requires_approval BOOLEAN NOT NULL DEFAULT FALSE,
    active_version INT NOT NULL DEFAULT 1,
    success_rate FLOAT DEFAULT 1.0,
    failure_rate FLOAT DEFAULT 0.0,
    sample_size INT DEFAULT 0,
    status TEXT NOT NULL DEFAULT 'ACTIVE', -- ACTIVE, TESTING, DEPRECATED
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.alone_strategy_versions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    strategy_id UUID NOT NULL REFERENCES public.alone_strategy_library(id) ON DELETE CASCADE,
    version INT NOT NULL,
    planning_sequence JSONB NOT NULL DEFAULT '[]'::jsonb,
    execution_steps JSONB NOT NULL DEFAULT '[]'::jsonb,
    expected_outcomes JSONB NOT NULL DEFAULT '[]'::jsonb,
    known_limitations TEXT[] DEFAULT ARRAY[]::TEXT[],
    change_reason TEXT NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE(strategy_id, version)
);

CREATE TABLE IF NOT EXISTS public.alone_strategy_execution_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    strategy_id UUID NOT NULL REFERENCES public.alone_strategy_library(id) ON DELETE CASCADE,
    strategy_version INT NOT NULL,
    task_id UUID,
    user_id TEXT NOT NULL,
    outcome TEXT NOT NULL, -- VERIFIED_SUCCESS, PARTIAL_SUCCESS, FAILED, BLOCKED, CANCELLED
    duration_ms INT NOT NULL,
    execution_notes TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- -----------------------------------------------------------------------------
-- 5. EXPERIENCE AND LEARNING DATABASE (Verified Outcomes & Patterns)
-- -----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS public.alone_task_experiences (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    task_id UUID,
    user_id TEXT NOT NULL,
    user_request TEXT NOT NULL,
    task_classification TEXT NOT NULL,
    strategy_id UUID REFERENCES public.alone_strategy_library(id) ON DELETE SET NULL,
    strategy_version INT,
    tools_used TEXT[] DEFAULT ARRAY[]::TEXT[],
    model_used TEXT DEFAULT 'stone-1.0',
    execution_duration_ms INT NOT NULL,
    outcome TEXT NOT NULL, -- VERIFIED_SUCCESS, PARTIAL_SUCCESS, FAILED, BLOCKED, CANCELLED
    verification_evidence JSONB DEFAULT '{}'::jsonb,
    failure_patterns TEXT[] DEFAULT ARRAY[]::TEXT[],
    reusable_lessons TEXT[] DEFAULT ARRAY[]::TEXT[],
    user_feedback_score INT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.alone_experience_steps (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    experience_id UUID NOT NULL REFERENCES public.alone_task_experiences(id) ON DELETE CASCADE,
    step_number INT NOT NULL,
    action TEXT NOT NULL,
    input_data JSONB DEFAULT '{}'::jsonb,
    output_data JSONB DEFAULT '{}'::jsonb,
    status TEXT NOT NULL,
    duration_ms INT,
    error_message TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- -----------------------------------------------------------------------------
-- 6. SKILL & TOOL REGISTRY
-- -----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS public.alone_skill_registry (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name TEXT NOT NULL UNIQUE,
    description TEXT NOT NULL,
    supported_platforms TEXT[] NOT NULL DEFAULT ARRAY['CLOUD'], -- CLOUD, ANDROID, MACOS, HYBRID
    required_permissions TEXT[] DEFAULT ARRAY[]::TEXT[],
    input_schema JSONB NOT NULL DEFAULT '{}'::jsonb,
    output_schema JSONB NOT NULL DEFAULT '{}'::jsonb,
    risk_level TEXT NOT NULL DEFAULT 'LOW',
    requires_approval BOOLEAN NOT NULL DEFAULT FALSE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.alone_tool_execution_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tool_name TEXT NOT NULL,
    user_id TEXT NOT NULL,
    task_id UUID,
    platform TEXT NOT NULL,
    status TEXT NOT NULL,
    duration_ms INT NOT NULL,
    error_message TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- -----------------------------------------------------------------------------
-- 7. MODEL EVALUATIONS & ROUTING
-- -----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS public.alone_model_evaluations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    model_name TEXT NOT NULL,
    task_category TEXT NOT NULL,
    quality_score FLOAT NOT NULL,
    latency_ms INT NOT NULL,
    token_usage INT,
    failure_category TEXT,
    evaluation_date TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- -----------------------------------------------------------------------------
-- 8. INDEXES FOR HIGH-THROUGHPUT RETRIEVAL & QUEUES
-- -----------------------------------------------------------------------------

CREATE INDEX IF NOT EXISTS idx_gh_cloud_tasks_user_status ON public.github_cloud_tasks(user_id, status);
CREATE INDEX IF NOT EXISTS idx_gh_cloud_tasks_status ON public.github_cloud_tasks(status);
CREATE INDEX IF NOT EXISTS idx_gh_task_logs_task ON public.github_task_logs(task_id, timestamp);
CREATE INDEX IF NOT EXISTS idx_gh_task_events_task ON public.github_task_events(task_id, timestamp);
CREATE INDEX IF NOT EXISTS idx_gh_task_approvals_task ON public.github_task_approvals(task_id, approval_status);
CREATE INDEX IF NOT EXISTS idx_gh_task_results_task ON public.github_task_results(task_id);

CREATE INDEX IF NOT EXISTS idx_alone_mem_user_cat ON public.alone_memory_items(user_id, category);
CREATE INDEX IF NOT EXISTS idx_alone_mem_user_approved ON public.alone_memory_items(user_id, is_approved);
CREATE INDEX IF NOT EXISTS idx_alone_strat_cat ON public.alone_strategy_library(problem_category, status);
CREATE INDEX IF NOT EXISTS idx_alone_exp_user ON public.alone_task_experiences(user_id, outcome);

-- -----------------------------------------------------------------------------
-- 9. ENABLE ROW LEVEL SECURITY (RLS)
-- -----------------------------------------------------------------------------

ALTER TABLE public.github_cloud_tasks ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.github_task_logs ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.github_task_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.github_task_approvals ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.github_task_results ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.github_task_checkpoints ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.github_task_verifications ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.alone_user_memory_profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.alone_memory_items ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.alone_memory_embeddings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.alone_task_experiences ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.alone_experience_steps ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.alone_tool_execution_history ENABLE ROW LEVEL SECURITY;

-- Service role & owner policies for tasks
DROP POLICY IF EXISTS "Task owner access" ON public.github_cloud_tasks;
CREATE POLICY "Task owner access" ON public.github_cloud_tasks
    FOR ALL
    USING (user_id = auth.uid()::text OR auth.role() = 'service_role' OR auth.role() = 'anon');

DROP POLICY IF EXISTS "Task logs access" ON public.github_task_logs;
CREATE POLICY "Task logs access" ON public.github_task_logs
    FOR ALL
    USING (auth.role() = 'service_role' OR auth.role() = 'anon');

DROP POLICY IF EXISTS "Task events access" ON public.github_task_events;
CREATE POLICY "Task events access" ON public.github_task_events
    FOR ALL
    USING (user_id = auth.uid()::text OR auth.role() = 'service_role' OR auth.role() = 'anon');

DROP POLICY IF EXISTS "Task approvals access" ON public.github_task_approvals;
CREATE POLICY "Task approvals access" ON public.github_task_approvals
    FOR ALL
    USING (user_id = auth.uid()::text OR auth.role() = 'service_role' OR auth.role() = 'anon');

DROP POLICY IF EXISTS "Task results access" ON public.github_task_results;
CREATE POLICY "Task results access" ON public.github_task_results
    FOR ALL
    USING (user_id = auth.uid()::text OR auth.role() = 'service_role' OR auth.role() = 'anon');

DROP POLICY IF EXISTS "Memory items access" ON public.alone_memory_items;
CREATE POLICY "Memory items access" ON public.alone_memory_items
    FOR ALL
    USING (user_id = auth.uid()::text OR auth.role() = 'service_role' OR auth.role() = 'anon');

DROP POLICY IF EXISTS "Experience items access" ON public.alone_task_experiences;
CREATE POLICY "Experience items access" ON public.alone_task_experiences
    FOR ALL
    USING (user_id = auth.uid()::text OR auth.role() = 'service_role' OR auth.role() = 'anon');

-- -----------------------------------------------------------------------------
-- 10. REALTIME PUBLICATION
-- -----------------------------------------------------------------------------

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_publication_tables WHERE pubname = 'supabase_realtime' AND tablename = 'github_cloud_tasks') THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.github_cloud_tasks;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_publication_tables WHERE pubname = 'supabase_realtime' AND tablename = 'github_task_events') THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.github_task_events;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_publication_tables WHERE pubname = 'supabase_realtime' AND tablename = 'github_task_results') THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.github_task_results;
    END IF;
EXCEPTION
    WHEN OTHERS THEN NULL;
END $$;

-- -----------------------------------------------------------------------------
-- 11. SEED DEFAULT CORE STRATEGIES
-- -----------------------------------------------------------------------------

INSERT INTO public.alone_strategy_library (
    strategy_name, strategy_slug, description, problem_category,
    applicable_conditions, required_capabilities, risk_level, requires_approval, active_version, success_rate, failure_rate, sample_size
) VALUES (
    'GitHub Repository Analysis',
    'github_repo_analysis',
    'Inspects code structure, dependencies, syntax, security hotspots, and generates actionable findings.',
    'GITHUB_ANALYSIS',
    '{"requires_github": true, "read_only": true}'::jsonb,
    ARRAY['github:contents:read', 'github:metadata:read'],
    'LOW',
    FALSE,
    1,
    0.98,
    0.02,
    45
) ON CONFLICT (strategy_slug) DO NOTHING;

INSERT INTO public.alone_strategy_library (
    strategy_name, strategy_slug, description, problem_category,
    applicable_conditions, required_capabilities, risk_level, requires_approval, active_version, success_rate, failure_rate, sample_size
) VALUES (
    'GitHub Issue Fix & Pull Request',
    'github_fix_and_pr',
    'Identifies problems, branches out, applies clean fixes, runs verification checks, and opens an authorized pull request.',
    'PR_GENERATION',
    '{"requires_github": true, "requires_write": true}'::jsonb,
    ARRAY['github:contents:write', 'github:pull_requests:write'],
    'HIGH',
    TRUE,
    1,
    0.95,
    0.05,
    32
) ON CONFLICT (strategy_slug) DO NOTHING;

