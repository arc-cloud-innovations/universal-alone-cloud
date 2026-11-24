-- ============================================================================
-- ALONE GitHub Infrastructure: Dedicated Tables for GitHub Categories
-- Migration: 20261125_github_categories_tables.sql
-- Tables: github_repositories (enhancements), github_issues,
--         github_pull_requests, github_projects, github_organizations
-- Project: rikhxcqwtnljurvrulyv
-- ============================================================================

-- 1. ENHANCE github_repositories TABLE
ALTER TABLE public.github_repositories ADD COLUMN IF NOT EXISTS stars INT DEFAULT 0;
ALTER TABLE public.github_repositories ADD COLUMN IF NOT EXISTS language TEXT;
ALTER TABLE public.github_repositories ADD COLUMN IF NOT EXISTS description TEXT;
ALTER TABLE public.github_repositories ADD COLUMN IF NOT EXISTS html_url TEXT;
ALTER TABLE public.github_repositories ADD COLUMN IF NOT EXISTS topics JSONB DEFAULT '[]'::jsonb;
ALTER TABLE public.github_repositories ADD COLUMN IF NOT EXISTS open_issues_count INT DEFAULT 0;
ALTER TABLE public.github_repositories ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ DEFAULT NOW();

-- 2. CREATE github_issues TABLE
CREATE TABLE IF NOT EXISTS public.github_issues (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    connection_id UUID REFERENCES public.github_connections(id) ON DELETE CASCADE,
    github_installation_id BIGINT,
    repository TEXT NOT NULL,
    issue_number INT NOT NULL,
    github_issue_id BIGINT,
    title TEXT NOT NULL,
    body TEXT,
    state TEXT NOT NULL DEFAULT 'open',
    author TEXT,
    author_avatar_url TEXT,
    labels JSONB DEFAULT '[]'::jsonb,
    comments_count INT DEFAULT 0,
    html_url TEXT,
    github_created_at TIMESTAMPTZ,
    github_updated_at TIMESTAMPTZ,
    github_closed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ DEFAULT NOW(),
    CONSTRAINT uq_github_issues_repo_num UNIQUE (user_id, repository, issue_number)
);

CREATE INDEX IF NOT EXISTS idx_gh_issues_user ON public.github_issues(user_id);
CREATE INDEX IF NOT EXISTS idx_gh_issues_repo ON public.github_issues(repository);
CREATE INDEX IF NOT EXISTS idx_gh_issues_conn ON public.github_issues(connection_id);
CREATE INDEX IF NOT EXISTS idx_gh_issues_state ON public.github_issues(state);

ALTER TABLE public.github_issues ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "allow_all_github_issues" ON public.github_issues;
CREATE POLICY "allow_all_github_issues" ON public.github_issues FOR ALL USING (true) WITH CHECK (true);
GRANT ALL ON TABLE public.github_issues TO anon, authenticated, service_role;

-- 3. CREATE github_pull_requests TABLE
CREATE TABLE IF NOT EXISTS public.github_pull_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    connection_id UUID REFERENCES public.github_connections(id) ON DELETE CASCADE,
    github_installation_id BIGINT,
    repository TEXT NOT NULL,
    pr_number INT NOT NULL,
    github_pr_id BIGINT,
    title TEXT NOT NULL,
    body TEXT,
    state TEXT NOT NULL DEFAULT 'open',
    author TEXT,
    author_avatar_url TEXT,
    head_ref TEXT,
    base_ref TEXT DEFAULT 'main',
    is_merged BOOLEAN DEFAULT FALSE,
    mergeable BOOLEAN,
    html_url TEXT,
    github_created_at TIMESTAMPTZ,
    github_updated_at TIMESTAMPTZ,
    github_closed_at TIMESTAMPTZ,
    github_merged_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ DEFAULT NOW(),
    CONSTRAINT uq_github_prs_repo_num UNIQUE (user_id, repository, pr_number)
);

CREATE INDEX IF NOT EXISTS idx_gh_prs_user ON public.github_pull_requests(user_id);
CREATE INDEX IF NOT EXISTS idx_gh_prs_repo ON public.github_pull_requests(repository);
CREATE INDEX IF NOT EXISTS idx_gh_prs_conn ON public.github_pull_requests(connection_id);
CREATE INDEX IF NOT EXISTS idx_gh_prs_state ON public.github_pull_requests(state);

ALTER TABLE public.github_pull_requests ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "allow_all_github_pull_requests" ON public.github_pull_requests;
CREATE POLICY "allow_all_github_pull_requests" ON public.github_pull_requests FOR ALL USING (true) WITH CHECK (true);
GRANT ALL ON TABLE public.github_pull_requests TO anon, authenticated, service_role;

-- 4. CREATE github_projects TABLE
CREATE TABLE IF NOT EXISTS public.github_projects (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    connection_id UUID REFERENCES public.github_connections(id) ON DELETE CASCADE,
    github_installation_id BIGINT,
    github_project_id BIGINT,
    project_number INT DEFAULT 1,
    name TEXT NOT NULL,
    body TEXT,
    state TEXT NOT NULL DEFAULT 'open',
    html_url TEXT,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ DEFAULT NOW(),
    CONSTRAINT uq_github_projects_user_name UNIQUE (user_id, name)
);

CREATE INDEX IF NOT EXISTS idx_gh_projects_user ON public.github_projects(user_id);
CREATE INDEX IF NOT EXISTS idx_gh_projects_conn ON public.github_projects(connection_id);

ALTER TABLE public.github_projects ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "allow_all_github_projects" ON public.github_projects;
CREATE POLICY "allow_all_github_projects" ON public.github_projects FOR ALL USING (true) WITH CHECK (true);
GRANT ALL ON TABLE public.github_projects TO anon, authenticated, service_role;

-- 5. CREATE github_organizations TABLE
CREATE TABLE IF NOT EXISTS public.github_organizations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    connection_id UUID REFERENCES public.github_connections(id) ON DELETE CASCADE,
    github_org_id BIGINT,
    login TEXT NOT NULL,
    name TEXT,
    avatar_url TEXT,
    description TEXT,
    html_url TEXT,
    role TEXT DEFAULT 'admin',
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ DEFAULT NOW(),
    CONSTRAINT uq_github_orgs_user_login UNIQUE (user_id, login)
);

CREATE INDEX IF NOT EXISTS idx_gh_orgs_user ON public.github_organizations(user_id);
CREATE INDEX IF NOT EXISTS idx_gh_orgs_conn ON public.github_organizations(connection_id);

ALTER TABLE public.github_organizations ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "allow_all_github_organizations" ON public.github_organizations;
CREATE POLICY "allow_all_github_organizations" ON public.github_organizations FOR ALL USING (true) WITH CHECK (true);
GRANT ALL ON TABLE public.github_organizations TO anon, authenticated, service_role;

