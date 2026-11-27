-- Create GitHub Account, Installation, and Repository tables for ALONE Cloud Automation
-- Supports per-user GitHub OAuth connections + active repository selection

CREATE TABLE IF NOT EXISTS public.github_connections (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    github_user_id BIGINT,
    github_username TEXT NOT NULL DEFAULT '',
    email TEXT,
    avatar_url TEXT,
    access_token TEXT,
    scope TEXT,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_github_connections_user_id ON public.github_connections(user_id);

CREATE TABLE IF NOT EXISTS public.github_installations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    github_installation_id BIGINT UNIQUE NOT NULL,
    account_login TEXT NOT NULL DEFAULT '',
    account_type TEXT DEFAULT 'User',
    repository_selection TEXT DEFAULT 'selected',
    permissions JSONB DEFAULT '{}'::jsonb,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_github_installations_user_id ON public.github_installations(user_id);

CREATE TABLE IF NOT EXISTS public.github_repositories (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    installation_id BIGINT,
    github_repo_id BIGINT,
    full_name TEXT NOT NULL,
    name TEXT NOT NULL DEFAULT '',
    owner TEXT NOT NULL DEFAULT '',
    default_branch TEXT NOT NULL DEFAULT 'main',
    private BOOLEAN NOT NULL DEFAULT FALSE,
    is_selected BOOLEAN NOT NULL DEFAULT TRUE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    html_url TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_github_repositories_user_id ON public.github_repositories(user_id);
CREATE INDEX IF NOT EXISTS idx_github_repositories_full_name ON public.github_repositories(full_name);

-- Row Level Security
ALTER TABLE public.github_connections ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.github_installations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.github_repositories ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "github_connections_user_rw" ON public.github_connections;
CREATE POLICY "github_connections_user_rw" ON public.github_connections
    FOR ALL
    USING (auth.uid()::text = user_id)
    WITH CHECK (auth.uid()::text = user_id);

DROP POLICY IF EXISTS "github_installations_user_rw" ON public.github_installations;
CREATE POLICY "github_installations_user_rw" ON public.github_installations
    FOR ALL
    USING (auth.uid()::text = user_id)
    WITH CHECK (auth.uid()::text = user_id);

DROP POLICY IF EXISTS "github_repositories_user_rw" ON public.github_repositories;
CREATE POLICY "github_repositories_user_rw" ON public.github_repositories
    FOR ALL
    USING (auth.uid()::text = user_id)
    WITH CHECK (auth.uid()::text = user_id);

NOTIFY pgrst, 'reload schema';
