-- ============================================================================
-- ALONE Production Security Hardening — Strict Tenant Isolation & Anon Revocation
-- Migration: 20261116_enforce_strict_tenant_isolation.sql
-- Project: rikhxcqwtnljurvrulyv
-- ============================================================================

-- Step 1: Drop all existing policies on all GitHub integration tables dynamically
DO $$
DECLARE
    pol RECORD;
BEGIN
    FOR pol IN
        SELECT policyname, tablename
        FROM pg_policies
        WHERE schemaname = 'public' AND tablename LIKE 'github_%'
    LOOP
        EXECUTE format('DROP POLICY IF EXISTS %I ON public.%I', pol.policyname, pol.tablename);
    END LOOP;
END $$;

-- Step 2: Force Row Level Security on all tables (applies RLS to table owner as well)
ALTER TABLE IF EXISTS public.github_connections ENABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS public.github_connections FORCE ROW LEVEL SECURITY;

ALTER TABLE IF EXISTS public.github_authorization_attempts ENABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS public.github_authorization_attempts FORCE ROW LEVEL SECURITY;

ALTER TABLE IF EXISTS public.github_installations ENABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS public.github_installations FORCE ROW LEVEL SECURITY;

ALTER TABLE IF EXISTS public.github_user_installations ENABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS public.github_user_installations FORCE ROW LEVEL SECURITY;

-- Step 3: Explicitly REVOKE ALL permissions from the anonymous ('anon') role
REVOKE ALL ON TABLE public.github_connections FROM anon;
REVOKE ALL ON TABLE public.github_authorization_attempts FROM anon;
REVOKE ALL ON TABLE public.github_installations FROM anon;
REVOKE ALL ON TABLE public.github_user_installations FROM anon;

-- Step 4: GRANT permissions only to authenticated and service_role
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.github_connections TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.github_authorization_attempts TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.github_installations TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.github_user_installations TO authenticated;

GRANT ALL ON TABLE public.github_connections TO service_role;
GRANT ALL ON TABLE public.github_authorization_attempts TO service_role;
GRANT ALL ON TABLE public.github_installations TO service_role;
GRANT ALL ON TABLE public.github_user_installations TO service_role;

-- Step 5: Strict Tenant Isolation Policies for github_connections
CREATE POLICY "users_select_own_github_connection"
    ON public.github_connections
    FOR SELECT
    TO authenticated
    USING (
        auth.uid()::text = user_id
        OR (auth.jwt() ->> 'email') = user_id
    );

CREATE POLICY "users_insert_own_github_connection"
    ON public.github_connections
    FOR INSERT
    TO authenticated
    WITH CHECK (
        auth.uid()::text = user_id
        OR (auth.jwt() ->> 'email') = user_id
    );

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

CREATE POLICY "users_delete_own_github_connection"
    ON public.github_connections
    FOR DELETE
    TO authenticated
    USING (
        auth.uid()::text = user_id
        OR (auth.jwt() ->> 'email') = user_id
    );

CREATE POLICY "service_role_manage_github_connections"
    ON public.github_connections
    FOR ALL
    TO service_role
    USING (true)
    WITH CHECK (true);

-- Step 6: Strict Single-Use Isolation for github_authorization_attempts
CREATE POLICY "users_select_own_attempts"
    ON public.github_authorization_attempts
    FOR SELECT
    TO authenticated
    USING (
        auth.uid()::text = user_id
        OR (auth.jwt() ->> 'email') = user_id
    );

CREATE POLICY "users_insert_own_attempts"
    ON public.github_authorization_attempts
    FOR INSERT
    TO authenticated
    WITH CHECK (
        auth.uid()::text = user_id
        OR (auth.jwt() ->> 'email') = user_id
    );

CREATE POLICY "service_role_manage_attempts"
    ON public.github_authorization_attempts
    FOR ALL
    TO service_role
    USING (true)
    WITH CHECK (true);

-- Step 7: Strict Tenant Isolation for github_user_installations
CREATE POLICY "users_select_own_installations"
    ON public.github_user_installations
    FOR SELECT
    TO authenticated
    USING (
        auth.uid()::text = user_id
        OR (auth.jwt() ->> 'email') = user_id
    );

CREATE POLICY "service_role_manage_user_installations"
    ON public.github_user_installations
    FOR ALL
    TO service_role
    USING (true)
    WITH CHECK (true);

-- Step 8: Controlled Read Policy for github_installations (Linked Users Only)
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

CREATE POLICY "service_role_manage_installations"
    ON public.github_installations
    FOR ALL
    TO service_role
    USING (true)
    WITH CHECK (true);
