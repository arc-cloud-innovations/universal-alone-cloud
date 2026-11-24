-- ============================================================================
-- ALONE Production Security Hardening — Phase 1: Row Level Security (RLS)
-- Removes unsafe open policies (USING true) and enforces tenant isolation.
-- Target Tables: github_connections, github_authorization_attempts,
--                github_installations, github_user_installations
-- Project: rikhxcqwtnljurvrulyv
-- ============================================================================

-- Step 1: Ensure RLS is enabled on all tables
ALTER TABLE IF EXISTS public.github_connections ENABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS public.github_authorization_attempts ENABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS public.github_installations ENABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS public.github_user_installations ENABLE ROW LEVEL SECURITY;

-- Step 2: Drop legacy and permissive development policies
DROP POLICY IF EXISTS "github_installations_public" ON public.github_installations;
DROP POLICY IF EXISTS "github_user_installations_public" ON public.github_user_installations;
DROP POLICY IF EXISTS "github_repositories_public" ON public.github_repositories;
DROP POLICY IF EXISTS "github_attempts_public" ON public.github_installation_attempts;
DROP POLICY IF EXISTS "github_events_public" ON public.github_webhook_events;
DROP POLICY IF EXISTS "github_connection_tickets_public" ON public.github_connection_tickets;
DROP POLICY IF EXISTS "Allow all access" ON public.github_connections;
DROP POLICY IF EXISTS "public_read_connections" ON public.github_connections;
DROP POLICY IF EXISTS "public_read_attempts" ON public.github_authorization_attempts;

-- Step 3: Hardened Policies for github_connections (Stage 1 Authentication)
-- Policy 3a: Users can only view their own GitHub connection
DROP POLICY IF EXISTS "users_select_own_github_connection" ON public.github_connections;
CREATE POLICY "users_select_own_github_connection"
    ON public.github_connections
    FOR SELECT
    TO authenticated
    USING (
        auth.uid()::text = user_id
        OR (auth.jwt() ->> 'email') = user_id
    );

-- Policy 3b: Users can only insert/link their own GitHub connection
DROP POLICY IF EXISTS "users_insert_own_github_connection" ON public.github_connections;
CREATE POLICY "users_insert_own_github_connection"
    ON public.github_connections
    FOR INSERT
    TO authenticated
    WITH CHECK (
        auth.uid()::text = user_id
        OR (auth.jwt() ->> 'email') = user_id
    );

-- Policy 3c: Users can update their own connection status
DROP POLICY IF EXISTS "users_update_own_github_connection" ON public.github_connections;
CREATE POLICY "users_update_own_github_connection"
    ON public.github_connections
    FOR UPDATE
    TO authenticated
    USING (
        auth.uid()::text = user_id
        OR (auth.jwt() ->> 'email') = user_id
    )
    WITH CHECK (
        auth.uid()::text = user_id
        OR (auth.jwt() ->> 'email') = user_id
    );

-- Policy 3d: Users can disconnect their own connection
DROP POLICY IF EXISTS "users_delete_own_github_connection" ON public.github_connections;
CREATE POLICY "users_delete_own_github_connection"
    ON public.github_connections
    FOR DELETE
    TO authenticated
    USING (
        auth.uid()::text = user_id
        OR (auth.jwt() ->> 'email') = user_id
    );

-- Policy 3e: Service role retains administrative management
DROP POLICY IF EXISTS "service_role_manage_github_connections" ON public.github_connections;
CREATE POLICY "service_role_manage_github_connections"
    ON public.github_connections
    FOR ALL
    TO service_role
    USING (true)
    WITH CHECK (true);


-- Step 4: Hardened Policies for github_authorization_attempts (CSRF States)
-- Policy 4a: Users can only view their own authorization attempts
DROP POLICY IF EXISTS "users_select_own_attempts" ON public.github_authorization_attempts;
CREATE POLICY "users_select_own_attempts"
    ON public.github_authorization_attempts
    FOR SELECT
    TO authenticated
    USING (
        auth.uid()::text = user_id
        OR (auth.jwt() ->> 'email') = user_id
    );

-- Policy 4b: Users can create their own single-use CSRF attempts
DROP POLICY IF EXISTS "users_insert_own_attempts" ON public.github_authorization_attempts;
CREATE POLICY "users_insert_own_attempts"
    ON public.github_authorization_attempts
    FOR INSERT
    TO authenticated
    WITH CHECK (
        auth.uid()::text = user_id
        OR (auth.jwt() ->> 'email') = user_id
    );

-- Policy 4c: Service role manages attempt lifecycle
DROP POLICY IF EXISTS "service_role_manage_attempts" ON public.github_authorization_attempts;
CREATE POLICY "service_role_manage_attempts"
    ON public.github_authorization_attempts
    FOR ALL
    TO service_role
    USING (true)
    WITH CHECK (true);


-- Step 5: Hardened Policies for github_user_installations (Stage 2 Isolation)
-- Policy 5a: Users can only view their linked installations
DROP POLICY IF EXISTS "users_select_own_installations" ON public.github_user_installations;
CREATE POLICY "users_select_own_installations"
    ON public.github_user_installations
    FOR SELECT
    TO authenticated
    USING (
        auth.uid()::text = user_id
        OR (auth.jwt() ->> 'email') = user_id
    );

-- Policy 5b: Service role manages user installation links
DROP POLICY IF EXISTS "service_role_manage_user_installations" ON public.github_user_installations;
CREATE POLICY "service_role_manage_user_installations"
    ON public.github_user_installations
    FOR ALL
    TO service_role
    USING (true)
    WITH CHECK (true);


-- Step 6: Hardened Policies for github_installations (App Metadata)
-- Policy 6a: Authenticated users can view installations they are authorized for
DROP POLICY IF EXISTS "users_select_authorized_installations" ON public.github_installations;
CREATE POLICY "users_select_authorized_installations"
    ON public.github_installations
    FOR SELECT
    TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.github_user_installations ui
            WHERE (
                ui.installation_id::text = github_installations.id::text
                OR ui.installation_id::text = github_installations.installation_id::text
            )
            AND (
                ui.user_id = auth.uid()::text
                OR ui.user_id = (auth.jwt() ->> 'email')
            )
        )
    );

-- Policy 6b: Service role manages GitHub App records
DROP POLICY IF EXISTS "service_role_manage_installations" ON public.github_installations;
CREATE POLICY "service_role_manage_installations"
    ON public.github_installations
    FOR ALL
    TO service_role
    USING (true)
    WITH CHECK (true);
