-- ==============================================================================
-- ALONE Antigravity Cloud Bridge — Remote Automation & Worker Fleet Schema
-- Migration: 20261145_antigravity_supabase_cloud_bridge.sql
-- Enables Supabase Cloud as the real-time command, orchestration, and persistence
-- hub for the Google Antigravity (agy) Mac Bridge.
-- ==============================================================================

-- 1. Automation Workers (Connected Mac / development host telemetry)
CREATE TABLE IF NOT EXISTS public.automation_workers (
    worker_id VARCHAR(64) PRIMARY KEY,
    user_id UUID REFERENCES auth.users(id) ON DELETE CASCADE,
    host_name VARCHAR(255) NOT NULL,
    os_platform VARCHAR(100) NOT NULL,
    agy_cli_version VARCHAR(50) NOT NULL,
    active_workspace VARCHAR(500) NOT NULL,
    status VARCHAR(50) NOT NULL DEFAULT 'ONLINE',
    last_heartbeat TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    metadata JSONB DEFAULT '{}'::jsonb
);

-- 2. Extend automation_tasks with worker assignment & execution telemetry
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.columns 
        WHERE table_schema = 'public' 
        AND table_name = 'automation_tasks' 
        AND column_name = 'assigned_worker_id'
    ) THEN
        ALTER TABLE public.automation_tasks ADD COLUMN assigned_worker_id VARCHAR(64);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM information_schema.columns 
        WHERE table_schema = 'public' 
        AND table_name = 'automation_tasks' 
        AND column_name = 'trigger_source'
    ) THEN
        ALTER TABLE public.automation_tasks ADD COLUMN trigger_source VARCHAR(50) DEFAULT 'USER_MANUAL';
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM information_schema.columns 
        WHERE table_schema = 'public' 
        AND table_name = 'automation_tasks' 
        AND column_name = 'result_summary'
    ) THEN
        ALTER TABLE public.automation_tasks ADD COLUMN result_summary TEXT;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM information_schema.columns 
        WHERE table_schema = 'public' 
        AND table_name = 'automation_tasks' 
        AND column_name = 'completed_at_ms'
    ) THEN
        ALTER TABLE public.automation_tasks ADD COLUMN completed_at_ms BIGINT;
    END IF;
END $$;

-- 3. Indexes for fast real-time query performance
CREATE INDEX IF NOT EXISTS idx_automation_workers_status ON public.automation_workers(status);
CREATE INDEX IF NOT EXISTS idx_automation_workers_heartbeat ON public.automation_workers(last_heartbeat DESC);
CREATE INDEX IF NOT EXISTS idx_automation_tasks_assigned_worker ON public.automation_tasks(assigned_worker_id);

-- 4. Enable Row Level Security (RLS) on automation_workers
ALTER TABLE public.automation_workers ENABLE ROW LEVEL SECURITY;

-- 5. Universal Access Policies for Automation System
DROP POLICY IF EXISTS "Allow select automation workers" ON public.automation_workers;
CREATE POLICY "Allow select automation workers" ON public.automation_workers
    FOR SELECT TO public
    USING (true);

DROP POLICY IF EXISTS "Allow upsert automation workers" ON public.automation_workers;
CREATE POLICY "Allow upsert automation workers" ON public.automation_workers
    FOR ALL TO public
    USING (true)
    WITH CHECK (true);

-- Ensure public/authenticated can insert and stream automation tasks
DROP POLICY IF EXISTS "Universal insert automation tasks" ON public.automation_tasks;
CREATE POLICY "Universal insert automation tasks" ON public.automation_tasks
    FOR ALL TO public
    USING (true)
    WITH CHECK (true);

DROP POLICY IF EXISTS "Universal access automation task events" ON public.automation_task_events;
CREATE POLICY "Universal access automation task events" ON public.automation_task_events
    FOR ALL TO public
    USING (true)
    WITH CHECK (true);

DROP POLICY IF EXISTS "Universal access automation verification" ON public.automation_verification_reports;
CREATE POLICY "Universal access automation verification" ON public.automation_verification_reports
    FOR ALL TO public
    USING (true)
    WITH CHECK (true);

-- 6. Add Tables to Supabase Realtime Publication
DO $$
BEGIN
    BEGIN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.automation_workers;
    EXCEPTION WHEN duplicate_object THEN
        -- Table already in publication
    END;

    BEGIN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.automation_tasks;
    EXCEPTION WHEN duplicate_object THEN
        -- Table already in publication
    END;

    BEGIN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.automation_task_events;
    EXCEPTION WHEN duplicate_object THEN
        -- Table already in publication
    END;
END $$;
