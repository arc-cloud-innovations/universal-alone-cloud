-- Migration: 20261104_create_cloud_tasks.sql
-- Grok-Bot Style Cloud Task Execution & Realtime Cross-Device Synchronization
-- Decouples mobile and desktop devices from local network ports / IP constraints.
-- Enables tasks, prompts, and automations to be dispatched and completed via Supabase Cloud.

CREATE TABLE IF NOT EXISTS public.cloud_tasks (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    source_device_id TEXT NOT NULL,
    target_device_id TEXT NOT NULL,
    task_type TEXT NOT NULL DEFAULT 'agent_command',
    payload JSONB NOT NULL DEFAULT '{}'::jsonb,
    status TEXT NOT NULL DEFAULT 'pending',
    result JSONB DEFAULT '{}'::jsonb,
    error_message TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    started_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ
);

-- Indexing for high-throughput cloud task polling and streaming
CREATE INDEX IF NOT EXISTS idx_cloud_tasks_user_target ON public.cloud_tasks (user_id, target_device_id, status);
CREATE INDEX IF NOT EXISTS idx_cloud_tasks_created_at ON public.cloud_tasks (created_at DESC);

-- Enable Row Level Security
ALTER TABLE public.cloud_tasks ENABLE ROW LEVEL SECURITY;

-- RLS Policies
DROP POLICY IF EXISTS "Users can read own cloud tasks" ON public.cloud_tasks;
CREATE POLICY "Users can read own cloud tasks"
    ON public.cloud_tasks
    FOR SELECT
    USING (auth.uid() = user_id OR auth.role() = 'service_role');

DROP POLICY IF EXISTS "Users can create own cloud tasks" ON public.cloud_tasks;
CREATE POLICY "Users can create own cloud tasks"
    ON public.cloud_tasks
    FOR INSERT
    WITH CHECK (auth.uid() = user_id OR auth.role() = 'service_role');

DROP POLICY IF EXISTS "Users can update own cloud tasks" ON public.cloud_tasks;
CREATE POLICY "Users can update own cloud tasks"
    ON public.cloud_tasks
    FOR UPDATE
    USING (auth.uid() = user_id OR auth.role() = 'service_role')
    WITH CHECK (auth.uid() = user_id OR auth.role() = 'service_role');

-- Enable Realtime on cloud_tasks
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables 
        WHERE pubname = 'supabase_realtime' 
          AND schemaname = 'public' 
          AND tablename = 'cloud_tasks'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.cloud_tasks;
    END IF;
EXCEPTION
    WHEN OTHERS THEN NULL;
END $$;

-- RPC: Post Cloud Task
CREATE OR REPLACE FUNCTION public.post_cloud_task(
    p_target_device_id TEXT,
    p_task_type TEXT,
    p_payload JSONB DEFAULT '{}'::jsonb,
    p_source_device_id TEXT DEFAULT 'android-primary-brain',
    p_user_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions, pg_temp
AS $$
DECLARE
    v_user_id UUID;
    v_task RECORD;
BEGIN
    v_user_id := COALESCE(auth.uid(), p_user_id);
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    INSERT INTO public.cloud_tasks (
        user_id,
        source_device_id,
        target_device_id,
        task_type,
        payload,
        status,
        created_at
    ) VALUES (
        v_user_id,
        p_source_device_id,
        p_target_device_id,
        p_task_type,
        p_payload,
        'pending',
        NOW()
    )
    RETURNING * INTO v_task;

    RETURN jsonb_build_object(
        'success', true,
        'task_id', v_task.id,
        'status', v_task.status,
        'created_at', v_task.created_at
    );
END;
$$;

-- RPC: Pull Pending Cloud Tasks
CREATE OR REPLACE FUNCTION public.pull_pending_cloud_tasks(
    p_device_id TEXT,
    p_limit INT DEFAULT 10,
    p_user_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions, pg_temp
AS $$
DECLARE
    v_user_id UUID;
    v_tasks JSONB;
BEGIN
    v_user_id := COALESCE(auth.uid(), p_user_id);
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    SELECT COALESCE(jsonb_agg(to_jsonb(t)), '[]'::jsonb)
    INTO v_tasks
    FROM (
        SELECT id, source_device_id, target_device_id, task_type, payload, status, created_at
        FROM public.cloud_tasks
        WHERE user_id = v_user_id
          AND target_device_id = p_device_id
          AND status = 'pending'
        ORDER BY created_at ASC
        LIMIT p_limit
    ) t;

    RETURN v_tasks;
END;
$$;

-- RPC: Complete Cloud Task
CREATE OR REPLACE FUNCTION public.complete_cloud_task(
    p_task_id UUID,
    p_result JSONB DEFAULT '{}'::jsonb,
    p_error TEXT DEFAULT NULL,
    p_user_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions, pg_temp
AS $$
DECLARE
    v_user_id UUID;
    v_status TEXT;
    v_task RECORD;
BEGIN
    v_user_id := COALESCE(auth.uid(), p_user_id);
    v_status := CASE WHEN p_error IS NOT NULL AND p_error != '' THEN 'failed' ELSE 'completed' END;

    UPDATE public.cloud_tasks
    SET
        status = v_status,
        result = p_result,
        error_message = p_error,
        completed_at = NOW()
    WHERE id = p_task_id
      AND (user_id = v_user_id OR v_user_id IS NULL)
    RETURNING * INTO v_task;

    IF v_task.id IS NULL THEN
        RETURN jsonb_build_object('success', false, 'error', 'Task not found');
    END IF;

    RETURN jsonb_build_object(
        'success', true,
        'task_id', v_task.id,
        'status', v_task.status,
        'completed_at', v_task.completed_at
    );
END;
$$;

GRANT EXECUTE ON FUNCTION public.post_cloud_task(TEXT, TEXT, JSONB, TEXT, UUID) TO authenticated, anon;
GRANT EXECUTE ON FUNCTION public.pull_pending_cloud_tasks(TEXT, INT, UUID) TO authenticated, anon;
GRANT EXECUTE ON FUNCTION public.complete_cloud_task(UUID, JSONB, TEXT, UUID) TO authenticated, anon;

