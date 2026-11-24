-- ============================================================================
-- ALONE GitHub Connections Lifecycle & Cloud Agent Integration Schema
-- Migration: 20261117_github_connections_lifecycle.sql
-- Project: rikhxcqwtnljurvrulyv
-- ============================================================================

-- 1. Upgrade github_connections table
CREATE TABLE IF NOT EXISTS public.github_connections (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    github_user_id BIGINT NOT NULL,
    github_username TEXT NOT NULL,
    github_display_name TEXT,
    github_avatar_url TEXT,
    oauth_status TEXT NOT NULL DEFAULT 'NOT_AUTHENTICATED',
    app_installation_status TEXT NOT NULL DEFAULT 'NOT_INSTALLED',
    connection_status TEXT NOT NULL DEFAULT 'INCOMPLETE',
    active_installation_id BIGINT,
    last_verified_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Ensure columns exist if table was previously created
ALTER TABLE public.github_connections ADD COLUMN IF NOT EXISTS github_display_name TEXT;
ALTER TABLE public.github_connections ADD COLUMN IF NOT EXISTS oauth_status TEXT NOT NULL DEFAULT 'NOT_AUTHENTICATED';
ALTER TABLE public.github_connections ADD COLUMN IF NOT EXISTS app_installation_status TEXT NOT NULL DEFAULT 'NOT_INSTALLED';
ALTER TABLE public.github_connections ADD COLUMN IF NOT EXISTS connection_status TEXT NOT NULL DEFAULT 'INCOMPLETE';
ALTER TABLE public.github_connections ADD COLUMN IF NOT EXISTS active_installation_id BIGINT;

-- Drop obsolete single user constraint if exists, allow multiple GitHub accounts per ALONE user
DO $$
BEGIN
    ALTER TABLE public.github_connections DROP CONSTRAINT IF EXISTS github_connections_user_id_key;
EXCEPTION
    WHEN OTHERS THEN NULL;
END $$;

-- Enforce multi-account uniqueness: (user_id, github_user_id)
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'uq_github_connections_user_github'
    ) THEN
        ALTER TABLE public.github_connections ADD CONSTRAINT uq_github_connections_user_github UNIQUE (user_id, github_user_id);
    END IF;
EXCEPTION
    WHEN OTHERS THEN NULL;
END $$;

-- 2. Upgrade / Create github_installations table
CREATE TABLE IF NOT EXISTS public.github_installations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    connection_id UUID REFERENCES public.github_connections(id) ON DELETE CASCADE,
    user_id TEXT NOT NULL,
    github_installation_id BIGINT UNIQUE,
    installation_id BIGINT,
    github_account_id BIGINT NOT NULL,
    github_account_login TEXT NOT NULL,
    github_account_type TEXT NOT NULL DEFAULT 'User',
    installation_status TEXT NOT NULL DEFAULT 'ACTIVE',
    repository_selection TEXT NOT NULL DEFAULT 'all',
    permissions JSONB DEFAULT '{}'::jsonb,
    installed_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_verified_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE public.github_installations ADD COLUMN IF NOT EXISTS connection_id UUID REFERENCES public.github_connections(id) ON DELETE CASCADE;
ALTER TABLE public.github_installations ADD COLUMN IF NOT EXISTS user_id TEXT;
ALTER TABLE public.github_installations ADD COLUMN IF NOT EXISTS github_installation_id BIGINT;
ALTER TABLE public.github_installations ADD COLUMN IF NOT EXISTS installation_status TEXT NOT NULL DEFAULT 'ACTIVE';
ALTER TABLE public.github_installations ADD COLUMN IF NOT EXISTS repository_selection TEXT NOT NULL DEFAULT 'all';
ALTER TABLE public.github_installations ADD COLUMN IF NOT EXISTS permissions JSONB DEFAULT '{}'::jsonb;
ALTER TABLE public.github_installations ADD COLUMN IF NOT EXISTS installed_at TIMESTAMPTZ DEFAULT NOW();

-- 3. Create / Upgrade github_repositories table
CREATE TABLE IF NOT EXISTS public.github_repositories (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    installation_record_id UUID REFERENCES public.github_installations(id) ON DELETE CASCADE,
    installation_id UUID REFERENCES public.github_installations(id) ON DELETE CASCADE,
    github_installation_id BIGINT,
    repository_id BIGINT,
    github_repository_id BIGINT UNIQUE,
    repository_name TEXT NOT NULL,
    full_name TEXT NOT NULL,
    owner_login TEXT,
    private BOOLEAN NOT NULL DEFAULT false,
    default_branch TEXT NOT NULL DEFAULT 'main',
    permissions JSONB DEFAULT '{}'::jsonb,
    access_status TEXT NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE public.github_repositories ADD COLUMN IF NOT EXISTS github_installation_id BIGINT;
ALTER TABLE public.github_repositories ADD COLUMN IF NOT EXISTS github_repository_id BIGINT;
ALTER TABLE public.github_repositories ADD COLUMN IF NOT EXISTS owner_login TEXT;
ALTER TABLE public.github_repositories ADD COLUMN IF NOT EXISTS access_status TEXT NOT NULL DEFAULT 'ACTIVE';
ALTER TABLE public.github_repositories ADD COLUMN IF NOT EXISTS permissions JSONB DEFAULT '{}'::jsonb;

-- 4. Create github_connection_events table
CREATE TABLE IF NOT EXISTS public.github_connection_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    connection_id UUID REFERENCES public.github_connections(id) ON DELETE CASCADE,
    installation_id BIGINT,
    event_type TEXT NOT NULL,
    event_status TEXT NOT NULL,
    stage TEXT NOT NULL,
    description TEXT,
    metadata JSONB DEFAULT '{}'::jsonb,
    error_code TEXT,
    error_message TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 5. Create github_connection_sessions table
CREATE TABLE IF NOT EXISTS public.github_connection_sessions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    github_connection_id UUID REFERENCES public.github_connections(id) ON DELETE CASCADE,
    state_hash TEXT NOT NULL UNIQUE,
    current_stage TEXT NOT NULL DEFAULT 'OAUTH',
    session_status TEXT NOT NULL DEFAULT 'ACTIVE',
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 6. Indexes for performance
CREATE INDEX IF NOT EXISTS idx_github_connections_user_id ON public.github_connections(user_id);
CREATE INDEX IF NOT EXISTS idx_github_connections_status ON public.github_connections(connection_status);
CREATE INDEX IF NOT EXISTS idx_github_installations_conn ON public.github_installations(connection_id);
CREATE INDEX IF NOT EXISTS idx_github_installations_user ON public.github_installations(user_id);
CREATE INDEX IF NOT EXISTS idx_github_installations_inst_id ON public.github_installations(github_installation_id);
CREATE INDEX IF NOT EXISTS idx_github_repositories_inst_rec ON public.github_repositories(installation_record_id);
CREATE INDEX IF NOT EXISTS idx_github_repositories_gh_inst ON public.github_repositories(github_installation_id);
CREATE INDEX IF NOT EXISTS idx_github_events_conn ON public.github_connection_events(connection_id);
CREATE INDEX IF NOT EXISTS idx_github_events_user ON public.github_connection_events(user_id);
CREATE INDEX IF NOT EXISTS idx_github_sessions_state ON public.github_connection_sessions(state_hash);

-- 7. Row Level Security (RLS)
ALTER TABLE public.github_connections ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.github_connections FORCE ROW LEVEL SECURITY;

ALTER TABLE public.github_installations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.github_installations FORCE ROW LEVEL SECURITY;

ALTER TABLE public.github_repositories ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.github_repositories FORCE ROW LEVEL SECURITY;

ALTER TABLE public.github_connection_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.github_connection_events FORCE ROW LEVEL SECURITY;

ALTER TABLE public.github_connection_sessions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.github_connection_sessions FORCE ROW LEVEL SECURITY;

-- Revoke all permissions from anon
REVOKE ALL ON TABLE public.github_connections FROM anon;
REVOKE ALL ON TABLE public.github_installations FROM anon;
REVOKE ALL ON TABLE public.github_repositories FROM anon;
REVOKE ALL ON TABLE public.github_connection_events FROM anon;
REVOKE ALL ON TABLE public.github_connection_sessions FROM anon;

-- Grant permissions to authenticated and service_role
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.github_connections TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.github_installations TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.github_repositories TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.github_connection_events TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.github_connection_sessions TO authenticated;

GRANT ALL ON TABLE public.github_connections TO service_role;
GRANT ALL ON TABLE public.github_installations TO service_role;
GRANT ALL ON TABLE public.github_repositories TO service_role;
GRANT ALL ON TABLE public.github_connection_events TO service_role;
GRANT ALL ON TABLE public.github_connection_sessions TO service_role;

-- Strict Tenant Isolation Policies
DROP POLICY IF EXISTS "users_manage_own_github_connections" ON public.github_connections;
CREATE POLICY "users_manage_own_github_connections"
    ON public.github_connections
    FOR ALL
    TO authenticated
    USING (auth.uid()::text = user_id OR (auth.jwt() ->> 'email') = user_id)
    WITH CHECK (auth.uid()::text = user_id OR (auth.jwt() ->> 'email') = user_id);

DROP POLICY IF EXISTS "users_manage_own_github_installations" ON public.github_installations;
CREATE POLICY "users_manage_own_github_installations"
    ON public.github_installations
    FOR ALL
    TO authenticated
    USING (auth.uid()::text = user_id OR (auth.jwt() ->> 'email') = user_id)
    WITH CHECK (auth.uid()::text = user_id OR (auth.jwt() ->> 'email') = user_id);

DROP POLICY IF EXISTS "users_select_own_github_repositories" ON public.github_repositories;
CREATE POLICY "users_select_own_github_repositories"
    ON public.github_repositories
    FOR ALL
    TO authenticated
    USING (
        installation_id IN (
            SELECT id FROM public.github_installations
            WHERE user_id = auth.uid()::text OR user_id = (auth.jwt() ->> 'email')
        )
        OR installation_record_id IN (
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
        installation_id IN (
            SELECT id FROM public.github_installations
            WHERE user_id = auth.uid()::text OR user_id = (auth.jwt() ->> 'email')
        )
        OR installation_record_id IN (
            SELECT id FROM public.github_installations
            WHERE user_id = auth.uid()::text OR user_id = (auth.jwt() ->> 'email')
        )
        OR github_installation_id IN (
            SELECT github_installation_id FROM public.github_installations
            WHERE (user_id = auth.uid()::text OR user_id = (auth.jwt() ->> 'email'))
              AND github_installation_id IS NOT NULL
        )
    );

DROP POLICY IF EXISTS "users_manage_own_github_events" ON public.github_connection_events;
CREATE POLICY "users_manage_own_github_events"
    ON public.github_connection_events
    FOR ALL
    TO authenticated
    USING (auth.uid()::text = user_id OR (auth.jwt() ->> 'email') = user_id)
    WITH CHECK (auth.uid()::text = user_id OR (auth.jwt() ->> 'email') = user_id);

DROP POLICY IF EXISTS "users_manage_own_github_sessions" ON public.github_connection_sessions;
CREATE POLICY "users_manage_own_github_sessions"
    ON public.github_connection_sessions
    FOR ALL
    TO authenticated
    USING (auth.uid()::text = user_id OR (auth.jwt() ->> 'email') = user_id)
    WITH CHECK (auth.uid()::text = user_id OR (auth.jwt() ->> 'email') = user_id);
