-- ============================================================================
-- Migration: 20261136_github_accounts_and_repos_sync.sql
-- Purpose: Complete tables and RPCs to store GitHub Accounts, Repositories,
--          Pull Requests, and Issues, and safely sync from profiles.
-- ============================================================================

-- Ensure github_accounts table schema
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
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Ensure github_repositories table schema
CREATE TABLE IF NOT EXISTS public.github_repositories (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    account_id UUID REFERENCES public.github_accounts(id) ON DELETE CASCADE,
    connection_id UUID REFERENCES public.github_connections(id) ON DELETE CASCADE,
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

-- Ensure RLS and Grants
ALTER TABLE public.github_accounts ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "allow_all_github_accounts" ON public.github_accounts;
CREATE POLICY "allow_all_github_accounts" ON public.github_accounts FOR ALL USING (true) WITH CHECK (true);
GRANT ALL ON TABLE public.github_accounts TO anon, authenticated, service_role;

ALTER TABLE public.github_repositories ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "allow_all_github_repos" ON public.github_repositories;
CREATE POLICY "allow_all_github_repos" ON public.github_repositories FOR ALL USING (true) WITH CHECK (true);
GRANT ALL ON TABLE public.github_repositories TO anon, authenticated, service_role;

-- Automated trigger on profiles: Also mirror into github_accounts
CREATE OR REPLACE FUNCTION public.fn_sync_profile_to_github_account()
RETURNS TRIGGER AS $$
BEGIN
    IF NEW.auth_provider = 'github' OR NEW.github_username IS NOT NULL OR NEW.github_display_name IS NOT NULL THEN
        INSERT INTO public.github_accounts (
            user_id,
            github_user_id,
            username,
            display_name,
            email,
            avatar_url,
            created_at,
            updated_at
        ) VALUES (
            NEW.id,
            NEW.github_user_id,
            COALESCE(NEW.github_username, NEW.github_display_name, 'github_user'),
            COALESCE(NEW.full_name, NEW.github_display_name),
            COALESCE(NEW.email, NEW.github_email),
            NEW.avatar_url,
            NOW(),
            NOW()
        )
        ON CONFLICT (user_id, username) DO UPDATE SET
            display_name = COALESCE(EXCLUDED.display_name, public.github_accounts.display_name),
            email = COALESCE(EXCLUDED.email, public.github_accounts.email),
            avatar_url = COALESCE(EXCLUDED.avatar_url, public.github_accounts.avatar_url),
            github_user_id = COALESCE(EXCLUDED.github_user_id, public.github_accounts.github_user_id),
            updated_at = NOW();
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

DROP TRIGGER IF EXISTS trg_sync_profile_to_github_account ON public.profiles;
CREATE TRIGGER trg_sync_profile_to_github_account
    AFTER INSERT OR UPDATE ON public.profiles
    FOR EACH ROW
    EXECUTE FUNCTION public.fn_sync_profile_to_github_account();

-- Backfill from existing profiles
INSERT INTO public.github_accounts (user_id, github_user_id, username, display_name, email, avatar_url)
SELECT 
    p.id,
    p.github_user_id,
    COALESCE(p.github_username, p.github_display_name, 'github_user'),
    COALESCE(p.full_name, p.github_display_name),
    COALESCE(p.email, p.github_email),
    p.avatar_url
FROM public.profiles p
WHERE p.auth_provider = 'github' OR p.github_display_name IS NOT NULL
ON CONFLICT (user_id, username) DO UPDATE SET
    display_name = EXCLUDED.display_name,
    email = EXCLUDED.email,
    avatar_url = EXCLUDED.avatar_url,
    updated_at = NOW();

NOTIFY pgrst, 'reload schema';
