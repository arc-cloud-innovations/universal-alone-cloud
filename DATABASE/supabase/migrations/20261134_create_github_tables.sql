-- ============================================================================
-- ALONE GitHub Database Infrastructure: Tables & Relations
-- Migration: 20261134_create_github_tables.sql
-- Creates: github_accounts, github_repositories, github_pull_requests,
--          github_issues, github_commits
-- Enables: Direct RLS for anon & authenticated roles
-- ============================================================================

-- 1. GITHUB ACCOUNTS / CONNECTIONS
CREATE TABLE IF NOT EXISTS public.github_accounts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    github_user_id BIGINT,
    username TEXT NOT NULL,
    display_name TEXT,
    email TEXT,
    avatar_url TEXT,
    bio TEXT,
    profile_url TEXT,
    public_repos_count INT DEFAULT 0,
    followers_count INT DEFAULT 0,
    following_count INT DEFAULT 0,
    access_token TEXT,
    raw_user_metadata JSONB DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_github_accounts_user_username UNIQUE (user_id, username)
);

CREATE INDEX IF NOT EXISTS idx_gh_accounts_user_id ON public.github_accounts(user_id);
CREATE INDEX IF NOT EXISTS idx_gh_accounts_username ON public.github_accounts(username);

ALTER TABLE public.github_accounts ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "allow_all_github_accounts" ON public.github_accounts;
CREATE POLICY "allow_all_github_accounts" ON public.github_accounts FOR ALL USING (true) WITH CHECK (true);
GRANT ALL ON TABLE public.github_accounts TO anon, authenticated, service_role;

-- Backward compatibility alias view or table if needed: github_connections
CREATE TABLE IF NOT EXISTS public.github_connections (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    github_user_id BIGINT,
    github_username TEXT NOT NULL,
    github_display_name TEXT,
    github_avatar_url TEXT,
    oauth_status TEXT NOT NULL DEFAULT 'AUTHENTICATED',
    app_installation_status TEXT NOT NULL DEFAULT 'NOT_INSTALLED',
    connection_status TEXT NOT NULL DEFAULT 'CONNECTED',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_github_connections_user_gh UNIQUE (user_id, github_username)
);

CREATE INDEX IF NOT EXISTS idx_github_connections_user ON public.github_connections(user_id);
CREATE INDEX IF NOT EXISTS idx_github_connections_uname ON public.github_connections(github_username);

ALTER TABLE public.github_connections ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "allow_all_github_connections" ON public.github_connections;
CREATE POLICY "allow_all_github_connections" ON public.github_connections FOR ALL USING (true) WITH CHECK (true);
GRANT ALL ON TABLE public.github_connections TO anon, authenticated, service_role;

-- 2. GITHUB REPOSITORIES
CREATE TABLE IF NOT EXISTS public.github_repositories (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    account_id UUID REFERENCES public.github_accounts(id) ON DELETE CASCADE,
    user_id TEXT NOT NULL,
    github_repo_id BIGINT,
    name TEXT NOT NULL,
    full_name TEXT NOT NULL,
    owner_login TEXT NOT NULL,
    html_url TEXT,
    description TEXT,
    is_private BOOLEAN DEFAULT FALSE,
    is_fork BOOLEAN DEFAULT FALSE,
    default_branch TEXT DEFAULT 'main',
    stars_count INT DEFAULT 0,
    forks_count INT DEFAULT 0,
    open_issues_count INT DEFAULT 0,
    primary_language TEXT,
    topics JSONB DEFAULT '[]'::jsonb,
    raw_data JSONB DEFAULT '{}'::jsonb,
    pushed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_github_repos_user_fullname UNIQUE (user_id, full_name)
);

CREATE INDEX IF NOT EXISTS idx_gh_repos_user_id ON public.github_repositories(user_id);
CREATE INDEX IF NOT EXISTS idx_gh_repos_fullname ON public.github_repositories(full_name);
CREATE INDEX IF NOT EXISTS idx_gh_repos_owner ON public.github_repositories(owner_login);

ALTER TABLE public.github_repositories ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "allow_all_github_repos" ON public.github_repositories;
CREATE POLICY "allow_all_github_repos" ON public.github_repositories FOR ALL USING (true) WITH CHECK (true);
GRANT ALL ON TABLE public.github_repositories TO anon, authenticated, service_role;

-- 3. GITHUB PULL REQUESTS
CREATE TABLE IF NOT EXISTS public.github_pull_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    repository_id UUID REFERENCES public.github_repositories(id) ON DELETE CASCADE,
    user_id TEXT NOT NULL,
    repository_name TEXT NOT NULL,
    pr_number INT NOT NULL,
    title TEXT NOT NULL,
    body TEXT,
    state TEXT NOT NULL DEFAULT 'open',
    author_login TEXT,
    html_url TEXT,
    is_merged BOOLEAN DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_github_prs_user_repo_num UNIQUE (user_id, repository_name, pr_number)
);

CREATE INDEX IF NOT EXISTS idx_gh_prs_user ON public.github_pull_requests(user_id);
CREATE INDEX IF NOT EXISTS idx_gh_prs_repo ON public.github_pull_requests(repository_name);

ALTER TABLE public.github_pull_requests ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "allow_all_github_prs" ON public.github_pull_requests;
CREATE POLICY "allow_all_github_prs" ON public.github_pull_requests FOR ALL USING (true) WITH CHECK (true);
GRANT ALL ON TABLE public.github_pull_requests TO anon, authenticated, service_role;

-- 4. GITHUB ISSUES
CREATE TABLE IF NOT EXISTS public.github_issues (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    repository_id UUID REFERENCES public.github_repositories(id) ON DELETE CASCADE,
    user_id TEXT NOT NULL,
    repository_name TEXT NOT NULL,
    issue_number INT NOT NULL,
    title TEXT NOT NULL,
    body TEXT,
    state TEXT NOT NULL DEFAULT 'open',
    author_login TEXT,
    html_url TEXT,
    comments_count INT DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_github_issues_user_repo_num UNIQUE (user_id, repository_name, issue_number)
);

CREATE INDEX IF NOT EXISTS idx_gh_issues_user ON public.github_issues(user_id);
CREATE INDEX IF NOT EXISTS idx_gh_issues_repo ON public.github_issues(repository_name);

ALTER TABLE public.github_issues ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "allow_all_github_issues" ON public.github_issues;
CREATE POLICY "allow_all_github_issues" ON public.github_issues FOR ALL USING (true) WITH CHECK (true);
GRANT ALL ON TABLE public.github_issues TO anon, authenticated, service_role;

-- 5. Notify PostgREST to reload schema cache
NOTIFY pgrst, 'reload schema';
