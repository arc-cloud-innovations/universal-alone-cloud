-- ============================================================================
-- ALONE GitHub User CRUD & Lifecycle Management Optimizations
-- Migration: 20261119_user_github_crud_optimizations.sql
-- Enables direct Select, Insert, Update, and Delete on all GitHub tables per user
-- ============================================================================

-- 1. Add direct user_id to github_repositories for fast single-table CRUD
ALTER TABLE public.github_repositories ADD COLUMN IF NOT EXISTS user_id TEXT;

-- 2. Backfill existing repository rows with their owner's user_id
UPDATE public.github_repositories r
SET user_id = i.user_id
FROM public.github_installations i
WHERE (r.installation_id = i.id OR r.installation_record_id = i.id OR r.github_installation_id = i.github_installation_id)
  AND r.user_id IS NULL;

-- If any remain null, backfill from connections
UPDATE public.github_repositories r
SET user_id = c.user_id
FROM public.github_connections c
WHERE r.user_id IS NULL AND c.active_installation_id = r.github_installation_id;

-- 3. Indexes for ultra-fast user CRUD
CREATE INDEX IF NOT EXISTS idx_github_repositories_user_id ON public.github_repositories(user_id);
CREATE INDEX IF NOT EXISTS idx_github_connections_user_status ON public.github_connections(user_id, connection_status);
CREATE INDEX IF NOT EXISTS idx_github_installations_user_status ON public.github_installations(user_id, installation_status);

-- 4. Enable full CRUD permissions for authenticated users on all GitHub tables
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.github_connections TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.github_installations TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.github_repositories TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.github_connection_events TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.github_connection_sessions TO authenticated;

-- 5. Comprehensive RLS Policies for Direct User CRUD (Select, Insert, Update, Delete)

-- A. github_connections
DROP POLICY IF EXISTS "users_manage_own_github_connections" ON public.github_connections;
CREATE POLICY "users_manage_own_github_connections"
    ON public.github_connections
    FOR ALL
    TO authenticated
    USING (auth.uid()::text = user_id OR (auth.jwt() ->> 'email') = user_id)
    WITH CHECK (auth.uid()::text = user_id OR (auth.jwt() ->> 'email') = user_id);

-- B. github_installations
DROP POLICY IF EXISTS "users_manage_own_github_installations" ON public.github_installations;
CREATE POLICY "users_manage_own_github_installations"
    ON public.github_installations
    FOR ALL
    TO authenticated
    USING (auth.uid()::text = user_id OR (auth.jwt() ->> 'email') = user_id)
    WITH CHECK (auth.uid()::text = user_id OR (auth.jwt() ->> 'email') = user_id);

-- C. github_repositories (supports direct user_id OR linked installation)
DROP POLICY IF EXISTS "users_select_own_github_repositories" ON public.github_repositories;
DROP POLICY IF EXISTS "users_manage_own_github_repositories" ON public.github_repositories;
CREATE POLICY "users_manage_own_github_repositories"
    ON public.github_repositories
    FOR ALL
    TO authenticated
    USING (
        auth.uid()::text = user_id 
        OR (auth.jwt() ->> 'email') = user_id
        OR installation_id IN (
            SELECT id FROM public.github_installations
            WHERE user_id = auth.uid()::text OR user_id = (auth.jwt() ->> 'email')
        )
        OR github_installation_id IN (
            SELECT github_installation_id FROM public.github_installations
            WHERE (user_id = auth.uid()::text OR user_id = (auth.jwt() ->> 'email'))
              AND github_installation_id IS NOT NULL
        )
    )
    WITH CHECK (
        auth.uid()::text = user_id 
        OR (auth.jwt() ->> 'email') = user_id
        OR installation_id IN (
            SELECT id FROM public.github_installations
            WHERE user_id = auth.uid()::text OR user_id = (auth.jwt() ->> 'email')
        )
        OR github_installation_id IN (
            SELECT github_installation_id FROM public.github_installations
            WHERE (user_id = auth.uid()::text OR user_id = (auth.jwt() ->> 'email'))
              AND github_installation_id IS NOT NULL
        )
    );

-- D. github_connection_events
DROP POLICY IF EXISTS "users_manage_own_github_events" ON public.github_connection_events;
CREATE POLICY "users_manage_own_github_events"
    ON public.github_connection_events
    FOR ALL
    TO authenticated
    USING (auth.uid()::text = user_id OR (auth.jwt() ->> 'email') = user_id)
    WITH CHECK (auth.uid()::text = user_id OR (auth.jwt() ->> 'email') = user_id);

-- E. github_connection_sessions
DROP POLICY IF EXISTS "users_manage_own_github_sessions" ON public.github_connection_sessions;
CREATE POLICY "users_manage_own_github_sessions"
    ON public.github_connection_sessions
    FOR ALL
    TO authenticated
    USING (auth.uid()::text = user_id OR (auth.jwt() ->> 'email') = user_id)
    WITH CHECK (auth.uid()::text = user_id OR (auth.jwt() ->> 'email') = user_id);

-- 6. Reload schema cache for PostgREST
NOTIFY pgrst, 'reload schema';

