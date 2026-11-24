-- ==============================================================================
-- ALONE Automation Agent — Independent Database Domain Schema
-- Migration: 20261141_alone_automation_agent_schema.sql
-- Establishes independent database tables for Antigravity-powered development tasks,
-- projects, approvals, execution events, and test verification without touching
-- existing Mistral AI or SparkX tables.
-- ==============================================================================

-- 1. Automation Projects Registry
CREATE TABLE IF NOT EXISTS public.automation_projects (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID REFERENCES auth.users(id) ON DELETE CASCADE,
    name VARCHAR(255) NOT NULL,
    description TEXT,
    repository_url VARCHAR(500),
    default_branch VARCHAR(100) DEFAULT 'main',
    working_directory VARCHAR(500),
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ DEFAULT NOW()
);

-- 2. Automation Tasks
CREATE TABLE IF NOT EXISTS public.automation_tasks (
    task_id VARCHAR(64) PRIMARY KEY,
    user_id UUID REFERENCES auth.users(id) ON DELETE CASCADE,
    project_id VARCHAR(64) NOT NULL DEFAULT 'alone-core',
    goal TEXT NOT NULL,
    branch_name VARCHAR(255) NOT NULL,
    status VARCHAR(50) NOT NULL DEFAULT 'CREATED',
    error_message TEXT,
    created_at_ms BIGINT NOT NULL,
    updated_at_ms BIGINT NOT NULL
);

-- 3. Automation Task Plans
CREATE TABLE IF NOT EXISTS public.automation_task_plans (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    task_id VARCHAR(64) REFERENCES public.automation_tasks(task_id) ON DELETE CASCADE,
    summary TEXT NOT NULL,
    steps JSONB NOT NULL DEFAULT '[]'::jsonb,
    risk_assessment VARCHAR(50) DEFAULT 'LOW',
    estimated_files_count INT DEFAULT 1,
    created_at_ms BIGINT NOT NULL
);

-- 4. Automation Task Events (Streaming logs & audit history)
CREATE TABLE IF NOT EXISTS public.automation_task_events (
    event_id VARCHAR(64) PRIMARY KEY,
    task_id VARCHAR(64) REFERENCES public.automation_tasks(task_id) ON DELETE CASCADE,
    event_type VARCHAR(50) NOT NULL,
    message TEXT NOT NULL,
    data JSONB DEFAULT '{}'::jsonb,
    timestamp_ms BIGINT NOT NULL
);

-- 5. Automation Approvals (Human-in-the-loop permission records)
CREATE TABLE IF NOT EXISTS public.automation_approvals (
    approval_id VARCHAR(64) PRIMARY KEY,
    task_id VARCHAR(64) REFERENCES public.automation_tasks(task_id) ON DELETE CASCADE,
    action_type VARCHAR(100) NOT NULL,
    description TEXT NOT NULL,
    diff_preview TEXT,
    status VARCHAR(50) DEFAULT 'PENDING',
    requested_at_ms BIGINT NOT NULL,
    resolved_at_ms BIGINT,
    resolved_by VARCHAR(255)
);

-- 6. Automation Verification Reports (Build & Test results)
CREATE TABLE IF NOT EXISTS public.automation_verification_reports (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    task_id VARCHAR(64) REFERENCES public.automation_tasks(task_id) ON DELETE CASCADE,
    build_passed BOOLEAN NOT NULL DEFAULT FALSE,
    tests_passed INT DEFAULT 0,
    tests_failed INT DEFAULT 0,
    tests_skipped INT DEFAULT 0,
    test_suite_output TEXT,
    diff_lines_added INT DEFAULT 0,
    diff_lines_removed INT DEFAULT 0,
    passed BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ DEFAULT NOW()
);

-- Indexes for ultra-fast query performance
CREATE INDEX IF NOT EXISTS idx_automation_tasks_user_id ON public.automation_tasks(user_id);
CREATE INDEX IF NOT EXISTS idx_automation_tasks_status ON public.automation_tasks(status);
CREATE INDEX IF NOT EXISTS idx_automation_task_events_task ON public.automation_task_events(task_id);
CREATE INDEX IF NOT EXISTS idx_automation_approvals_task ON public.automation_approvals(task_id);

-- Enable Row Level Security (RLS)
ALTER TABLE public.automation_projects ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.automation_tasks ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.automation_task_plans ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.automation_task_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.automation_approvals ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.automation_verification_reports ENABLE ROW LEVEL SECURITY;

-- Multi-Tenant RLS Policies (User isolation)
CREATE POLICY "Users can manage their own automation projects"
    ON public.automation_projects FOR ALL
    USING (auth.uid() = user_id);

CREATE POLICY "Users can manage their own automation tasks"
    ON public.automation_tasks FOR ALL
    USING (auth.uid() = user_id OR user_id IS NULL);

CREATE POLICY "Users can view their automation task plans"
    ON public.automation_task_plans FOR ALL
    USING (EXISTS (
        SELECT 1 FROM public.automation_tasks t
        WHERE t.task_id = automation_task_plans.task_id
        AND (t.user_id = auth.uid() OR t.user_id IS NULL)
    ));

CREATE POLICY "Users can view their automation task events"
    ON public.automation_task_events FOR ALL
    USING (EXISTS (
        SELECT 1 FROM public.automation_tasks t
        WHERE t.task_id = automation_task_events.task_id
        AND (t.user_id = auth.uid() OR t.user_id IS NULL)
    ));

CREATE POLICY "Users can manage their automation approvals"
    ON public.automation_approvals FOR ALL
    USING (EXISTS (
        SELECT 1 FROM public.automation_tasks t
        WHERE t.task_id = automation_approvals.task_id
        AND (t.user_id = auth.uid() OR t.user_id IS NULL)
    ));

CREATE POLICY "Users can view their automation verification reports"
    ON public.automation_verification_reports FOR ALL
    USING (EXISTS (
        SELECT 1 FROM public.automation_tasks t
        WHERE t.task_id = automation_verification_reports.task_id
        AND (t.user_id = auth.uid() OR t.user_id IS NULL)
    ));
