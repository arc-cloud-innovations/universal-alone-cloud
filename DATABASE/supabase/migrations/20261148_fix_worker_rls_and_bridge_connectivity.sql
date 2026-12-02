-- ==============================================================================
-- ALONE — Fix Worker RLS & Bridge Connectivity after 20261146
-- Migration: 20261148_fix_worker_rls_and_bridge_connectivity.sql
-- ==============================================================================

-- 1. Allow authenticated & anon (HomeScreen pre-auth status) to read worker telemetry
DROP POLICY IF EXISTS "Users read own automation_workers" ON public.automation_workers;
CREATE POLICY "Users read own or shared automation_workers" ON public.automation_workers
    FOR SELECT TO authenticated, anon
    USING (auth.uid() = user_id OR user_id IS NULL);

-- 2. Ensure authenticated users can read/insert/update their own automation_tasks & events
DROP POLICY IF EXISTS "Users manage own automation_tasks" ON public.automation_tasks;
CREATE POLICY "Users manage own automation_tasks" ON public.automation_tasks
    FOR ALL TO authenticated
    USING (auth.uid() = user_id OR user_id IS NULL)
    WITH CHECK (auth.uid() = user_id OR user_id IS NULL);

DROP POLICY IF EXISTS "Users manage own automation_task_events" ON public.automation_task_events;
CREATE POLICY "Users manage own automation_task_events" ON public.automation_task_events
    FOR SELECT TO authenticated
    USING (EXISTS (
        SELECT 1 FROM public.automation_tasks t
        WHERE t.task_id = automation_task_events.task_id
        AND (t.user_id = auth.uid() OR t.user_id IS NULL)
    ));
