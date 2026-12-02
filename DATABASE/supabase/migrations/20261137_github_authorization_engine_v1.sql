-- ============================================================================
-- ALONE GitHub Database Infrastructure: Engine 1.0 Authorization Schema
-- Migration: 20261137_github_authorization_engine_v1.sql
-- Project: rikhxcqwtnljurvrulyv
-- ============================================================================

-- 1. GITHUB AUTHORIZATION STATES (Single-use, cryptographically secure state store)
CREATE TABLE IF NOT EXISTS public.github_authorization_states (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    state_hash TEXT NOT NULL UNIQUE,
    redirect_uri TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_gh_auth_states_hash ON public.github_authorization_states(state_hash);
CREATE INDEX IF NOT EXISTS idx_gh_auth_states_user ON public.github_authorization_states(user_id);

ALTER TABLE public.github_authorization_states ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "allow_auth_states_all" ON public.github_authorization_states;
CREATE POLICY "allow_auth_states_all" ON public.github_authorization_states FOR ALL USING (true) WITH CHECK (true);
GRANT ALL ON TABLE public.github_authorization_states TO anon, authenticated, service_role;

-- 2. GITHUB INSTALLATIONS
CREATE TABLE IF NOT EXISTS public.github_installations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    github_installation_id BIGINT NOT NULL UNIQUE,
    github_account_id BIGINT NOT NULL,
    github_account_login TEXT NOT NULL,
    github_account_type TEXT NOT NULL DEFAULT 'User', -- 'User' or 'Organization'
    target_type TEXT NOT NULL DEFAULT 'User',
    repository_selection TEXT NOT NULL DEFAULT 'selected', -- 'all' or 'selected'
    permissions JSONB NOT NULL DEFAULT '{}'::jsonb,
    events JSONB DEFAULT '[]'::jsonb,
    status TEXT NOT NULL DEFAULT 'ACTIVE', -- 'ACTIVE', 'SUSPENDED', 'PENDING_APPROVAL', 'REVOKED'
    installed_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_verified_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_gh_inst_user_id ON public.github_installations(user_id);
CREATE INDEX IF NOT EXISTS idx_gh_inst_gh_id ON public.github_installations(github_installation_id);
CREATE INDEX IF NOT EXISTS idx_gh_inst_login ON public.github_installations(github_account_login);

ALTER TABLE public.github_installations ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "allow_all_github_installations" ON public.github_installations;
CREATE POLICY "allow_all_github_installations" ON public.github_installations FOR ALL USING (true) WITH CHECK (true);
GRANT ALL ON TABLE public.github_installations TO anon, authenticated, service_role;

-- 3. ENSURE GITHUB_REPOSITORIES COLUMNS SUPPORT INSTALLATION LINKAGE
ALTER TABLE public.github_repositories ADD COLUMN IF NOT EXISTS installation_id UUID REFERENCES public.github_installations(id) ON DELETE CASCADE;
ALTER TABLE public.github_repositories ADD COLUMN IF NOT EXISTS github_installation_id BIGINT;
ALTER TABLE public.github_repositories ADD COLUMN IF NOT EXISTS permissions JSONB DEFAULT '{}'::jsonb;
ALTER TABLE public.github_repositories ADD COLUMN IF NOT EXISTS access_status TEXT NOT NULL DEFAULT 'ACTIVE';

CREATE INDEX IF NOT EXISTS idx_gh_repos_inst_id ON public.github_repositories(installation_id);
CREATE INDEX IF NOT EXISTS idx_gh_repos_gh_inst_id ON public.github_repositories(github_installation_id);

-- 4. GITHUB WEBHOOK EVENTS (Audit log for idempotency and traceability)
CREATE TABLE IF NOT EXISTS public.github_webhook_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    github_delivery_id TEXT UNIQUE,
    event_type TEXT NOT NULL,
    action TEXT,
    installation_id BIGINT,
    repository_id BIGINT,
    payload JSONB NOT NULL DEFAULT '{}'::jsonb,
    processing_status TEXT NOT NULL DEFAULT 'PROCESSED', -- 'PENDING', 'PROCESSED', 'FAILED'
    error_message TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_gh_webhooks_delivery ON public.github_webhook_events(github_delivery_id);
CREATE INDEX IF NOT EXISTS idx_gh_webhooks_inst_id ON public.github_webhook_events(installation_id);

ALTER TABLE public.github_webhook_events ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "allow_all_github_webhooks" ON public.github_webhook_events;
CREATE POLICY "allow_all_github_webhooks" ON public.github_webhook_events FOR ALL USING (true) WITH CHECK (true);
GRANT ALL ON TABLE public.github_webhook_events TO anon, authenticated, service_role;
