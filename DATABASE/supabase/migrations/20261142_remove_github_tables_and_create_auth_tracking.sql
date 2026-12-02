-- ==============================================================================
-- ALONE AI ASSISTANT — Remove GitHub Tables & Establish Auth Event Logging
-- Migration: 20261142_remove_github_tables_and_create_auth_tracking.sql
-- Project: rikhxcqwtnljurvrulyv
-- ==============================================================================

-- 1. DROP GITHUB VIEWS AND TRIGGERS FIRST
DROP TRIGGER IF EXISTS trg_sync_profile_to_github_account ON public.profiles;
DROP FUNCTION IF EXISTS public.fn_sync_profile_to_github_account() CASCADE;
DROP FUNCTION IF EXISTS public.purge_github_user_data(UUID) CASCADE;
DROP FUNCTION IF EXISTS public.cleanup_uninstalled_github_repos() CASCADE;
DROP FUNCTION IF EXISTS public.verify_github_connection_ticket(TEXT) CASCADE;
DROP FUNCTION IF EXISTS public.switch_alone_mode(UUID, TEXT, TEXT, TEXT) CASCADE;

DROP VIEW IF EXISTS public.github_user_repositories CASCADE;
DROP VIEW IF EXISTS public.github_overview CASCADE;
DROP VIEW IF EXISTS public.github_activity_summary CASCADE;

-- 2. DROP ALL GITHUB RELATED TABLES (CASCADE to clear foreign keys)
DROP TABLE IF EXISTS public.github_commits CASCADE;
DROP TABLE IF EXISTS public.github_issues CASCADE;
DROP TABLE IF EXISTS public.github_pull_requests CASCADE;
DROP TABLE IF EXISTS public.github_projects CASCADE;
DROP TABLE IF EXISTS public.github_organizations CASCADE;
DROP TABLE IF EXISTS public.github_repositories CASCADE;
DROP TABLE IF EXISTS public.github_connection_sessions CASCADE;
DROP TABLE IF EXISTS public.github_connection_events CASCADE;
DROP TABLE IF EXISTS public.github_connection_tickets CASCADE;
DROP TABLE IF EXISTS public.github_webhook_events CASCADE;
DROP TABLE IF EXISTS public.github_installation_attempts CASCADE;
DROP TABLE IF EXISTS public.github_authorization_attempts CASCADE;
DROP TABLE IF EXISTS public.github_user_installations CASCADE;
DROP TABLE IF EXISTS public.github_installations CASCADE;
DROP TABLE IF EXISTS public.github_connections CASCADE;
DROP TABLE IF EXISTS public.github_accounts CASCADE;
DROP TABLE IF EXISTS public.github_authorization_states CASCADE;
DROP TABLE IF EXISTS public.github_credentials CASCADE;
DROP TABLE IF EXISTS public.github_authorization_events CASCADE;

-- Drop GitHub Cloud Tasks & Execution Tables
DROP TABLE IF EXISTS public.github_task_verifications CASCADE;
DROP TABLE IF EXISTS public.github_task_checkpoints CASCADE;
DROP TABLE IF EXISTS public.github_task_results CASCADE;
DROP TABLE IF EXISTS public.github_task_approvals CASCADE;
DROP TABLE IF EXISTS public.github_task_events CASCADE;
DROP TABLE IF EXISTS public.github_task_logs CASCADE;
DROP TABLE IF EXISTS public.github_cloud_tasks CASCADE;

-- Drop UGCE (Universal GitHub Control Engine) Tables
DROP TABLE IF EXISTS public.ugce_audit_events CASCADE;
DROP TABLE IF EXISTS public.ugce_worker_sessions CASCADE;
DROP TABLE IF EXISTS public.ugce_knowledge_edges CASCADE;
DROP TABLE IF EXISTS public.ugce_knowledge_nodes CASCADE;
DROP TABLE IF EXISTS public.ugce_repository_indexes CASCADE;
DROP TABLE IF EXISTS public.ugce_approvals CASCADE;
DROP TABLE IF EXISTS public.ugce_execution_logs CASCADE;
DROP TABLE IF EXISTS public.ugce_task_checkpoints CASCADE;
DROP TABLE IF EXISTS public.ugce_task_steps CASCADE;
DROP TABLE IF EXISTS public.ugce_tasks CASCADE;

-- Drop Mode Switch Tables
DROP TABLE IF EXISTS public.alone_mode_requests CASCADE;
DROP TABLE IF EXISTS public.user_agent_modes CASCADE;

-- 3. RELAX PROFILES FOREIGN KEY TO ACCEPT ANY AUTH PROVIDER ID
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.table_constraints 
        WHERE constraint_name = 'profiles_id_fkey' AND table_name = 'profiles'
    ) THEN
        ALTER TABLE public.profiles DROP CONSTRAINT profiles_id_fkey;
    END IF;
END $$;

-- 4. CREATE ALONE USER REGISTRATIONS TABLE
-- Tracks every user registration across Email, Google, etc.
CREATE TABLE IF NOT EXISTS public.alone_user_registrations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    email TEXT NOT NULL,
    full_name TEXT NOT NULL DEFAULT '',
    auth_provider TEXT NOT NULL DEFAULT 'email',
    avatar_url TEXT DEFAULT '',
    device_model TEXT DEFAULT '',
    device_os TEXT DEFAULT 'Android',
    app_version TEXT DEFAULT '1.0.0',
    metadata JSONB DEFAULT '{}'::jsonb,
    registered_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_user_reg_email ON public.alone_user_registrations(email);
CREATE INDEX IF NOT EXISTS idx_user_reg_user_id ON public.alone_user_registrations(user_id);
CREATE INDEX IF NOT EXISTS idx_user_reg_time ON public.alone_user_registrations(registered_at DESC);

ALTER TABLE public.alone_user_registrations ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "allow_anon_and_auth_registrations" ON public.alone_user_registrations;
CREATE POLICY "allow_anon_and_auth_registrations" ON public.alone_user_registrations
    FOR ALL
    USING (true)
    WITH CHECK (true);

GRANT ALL ON TABLE public.alone_user_registrations TO anon, authenticated, service_role;

-- 5. CREATE ALONE USER LOGINS TABLE
-- Tracks every login event across all devices and authentication methods.
CREATE TABLE IF NOT EXISTS public.alone_user_logins (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    email TEXT NOT NULL,
    full_name TEXT NOT NULL DEFAULT '',
    auth_provider TEXT NOT NULL DEFAULT 'email',
    device_model TEXT DEFAULT '',
    device_os TEXT DEFAULT 'Android',
    ip_address TEXT DEFAULT '',
    status TEXT NOT NULL DEFAULT 'SUCCESS',
    login_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_user_logins_email ON public.alone_user_logins(email);
CREATE INDEX IF NOT EXISTS idx_user_logins_user_id ON public.alone_user_logins(user_id);
CREATE INDEX IF NOT EXISTS idx_user_logins_time ON public.alone_user_logins(login_at DESC);

ALTER TABLE public.alone_user_logins ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "allow_anon_and_auth_logins" ON public.alone_user_logins;
CREATE POLICY "allow_anon_and_auth_logins" ON public.alone_user_logins
    FOR ALL
    USING (true)
    WITH CHECK (true);

GRANT ALL ON TABLE public.alone_user_logins TO anon, authenticated, service_role;

-- 6. ENSURE PROFILES TABLE HAS UNRESTRICTED PERMISSIONS FOR CLIENT SYNC
ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "profiles_unrestricted_crud" ON public.profiles;
CREATE POLICY "profiles_unrestricted_crud" ON public.profiles
    FOR ALL
    USING (true)
    WITH CHECK (true);

GRANT ALL ON TABLE public.profiles TO anon, authenticated, service_role;
