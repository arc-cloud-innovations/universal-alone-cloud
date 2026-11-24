-- ============================================================================
-- ALONE GitHub Account Authentication & Authorization System
-- Stage 1: GitHub Identity Authentication
-- Stage 2: GitHub App Repository Authorization
-- Project: rikhxcqwtnljurvrulyv
-- ============================================================================

-- 1. Table: github_connections (Stage 1 Authentication)
CREATE TABLE IF NOT EXISTS public.github_connections (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL UNIQUE,
    github_user_id BIGINT NOT NULL,
    github_username TEXT NOT NULL,
    github_avatar_url TEXT,
    authentication_status TEXT NOT NULL DEFAULT 'NOT_CONNECTED',
    authenticated_at TIMESTAMPTZ,
    last_verified_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 2. Table: github_installations (Stage 2 GitHub App Installations)
CREATE TABLE IF NOT EXISTS public.github_installations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    installation_id BIGINT UNIQUE NOT NULL,
    github_account_id BIGINT NOT NULL,
    github_account_login TEXT NOT NULL,
    github_account_type TEXT NOT NULL,
    repository_selection TEXT DEFAULT 'selected',
    permissions_json JSONB DEFAULT '{}'::jsonb,
    authorization_status TEXT NOT NULL DEFAULT 'NOT_AUTHORIZED',
    authorized_at TIMESTAMPTZ,
    last_verified_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 3. Table: github_user_installations (User-to-Installation Isolation)
CREATE TABLE IF NOT EXISTS public.github_user_installations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    installation_id BIGINT NOT NULL,
    authorization_status TEXT NOT NULL DEFAULT 'NOT_AUTHORIZED',
    connected_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    disconnected_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE(user_id, installation_id)
);

-- 4. Table: github_authorization_attempts (Single-Use CSRF States)
CREATE TABLE IF NOT EXISTS public.github_authorization_attempts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    state_hash TEXT NOT NULL UNIQUE,
    stage TEXT NOT NULL DEFAULT 'authorization',
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Enable Row Level Security (RLS)
ALTER TABLE public.github_connections ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.github_installations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.github_user_installations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.github_authorization_attempts ENABLE ROW LEVEL SECURITY;

-- Indexes for high-performance lookup
CREATE INDEX IF NOT EXISTS idx_github_conn_user ON public.github_connections(user_id);
CREATE INDEX IF NOT EXISTS idx_github_inst_id ON public.github_installations(installation_id);
CREATE INDEX IF NOT EXISTS idx_github_uinst_user ON public.github_user_installations(user_id);
CREATE INDEX IF NOT EXISTS idx_github_attempts_hash ON public.github_authorization_attempts(state_hash);

