-- ============================================================================
-- ALONE GitHub Infrastructure: Full Fix for Tickets, Events, Tables & Constraints
-- Migration: 20261124_fix_github_tables_tickets_events_constraints.sql
-- Project: rikhxcqwtnljurvrulyv
-- ============================================================================

-- 1. Fix github_installations constraints
ALTER TABLE public.github_installations ALTER COLUMN account_type DROP NOT NULL;
ALTER TABLE public.github_installations ALTER COLUMN account_type SET DEFAULT 'User';
ALTER TABLE public.github_installations ADD COLUMN IF NOT EXISTS github_account_type TEXT DEFAULT 'User';
ALTER TABLE public.github_installations ALTER COLUMN github_account_id DROP NOT NULL;
ALTER TABLE public.github_installations ALTER COLUMN github_account_login DROP NOT NULL;

-- 2. Fix github_repositories constraints
ALTER TABLE public.github_repositories ALTER COLUMN owner DROP NOT NULL;
ALTER TABLE public.github_repositories ALTER COLUMN repository_id DROP NOT NULL;
ALTER TABLE public.github_repositories ALTER COLUMN installation_record_id DROP NOT NULL;
ALTER TABLE public.github_repositories ADD COLUMN IF NOT EXISTS user_id TEXT;
ALTER TABLE public.github_repositories ADD COLUMN IF NOT EXISTS owner_login TEXT;

-- 3. Upgrade and configure github_connection_tickets table
CREATE TABLE IF NOT EXISTS public.github_connection_tickets (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    installation_id BIGINT,
    connection_id UUID REFERENCES public.github_connections(id) ON DELETE CASCADE,
    ticket_code TEXT,
    ticket_hash TEXT,
    status TEXT NOT NULL DEFAULT 'ACTIVE',
    expires_at TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE public.github_connection_tickets ADD COLUMN IF NOT EXISTS connection_id UUID REFERENCES public.github_connections(id) ON DELETE CASCADE;
ALTER TABLE public.github_connection_tickets ADD COLUMN IF NOT EXISTS ticket_code TEXT;
ALTER TABLE public.github_connection_tickets ADD COLUMN IF NOT EXISTS status TEXT NOT NULL DEFAULT 'ACTIVE';
ALTER TABLE public.github_connection_tickets ALTER COLUMN installation_id DROP NOT NULL;

-- 4. Upgrade and configure github_connection_sessions table
CREATE TABLE IF NOT EXISTS public.github_connection_sessions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    github_connection_id UUID REFERENCES public.github_connections(id) ON DELETE CASCADE,
    connection_id UUID REFERENCES public.github_connections(id) ON DELETE CASCADE,
    state_hash TEXT NOT NULL,
    current_stage TEXT NOT NULL DEFAULT 'OAUTH',
    session_status TEXT NOT NULL DEFAULT 'ACTIVE',
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE public.github_connection_sessions ADD COLUMN IF NOT EXISTS connection_id UUID REFERENCES public.github_connections(id) ON DELETE CASCADE;

-- 5. Row Level Security & Permissions on all GitHub tables
ALTER TABLE public.github_connections ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "allow_all_connections" ON public.github_connections;
CREATE POLICY "allow_all_connections" ON public.github_connections FOR ALL USING (true) WITH CHECK (true);
GRANT ALL ON TABLE public.github_connections TO anon, authenticated, service_role;

ALTER TABLE public.github_installations ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "allow_all_installations" ON public.github_installations;
CREATE POLICY "allow_all_installations" ON public.github_installations FOR ALL USING (true) WITH CHECK (true);
GRANT ALL ON TABLE public.github_installations TO anon, authenticated, service_role;

ALTER TABLE public.github_repositories ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "allow_all_repositories" ON public.github_repositories;
CREATE POLICY "allow_all_repositories" ON public.github_repositories FOR ALL USING (true) WITH CHECK (true);
GRANT ALL ON TABLE public.github_repositories TO anon, authenticated, service_role;

ALTER TABLE public.github_connection_events ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "allow_all_events" ON public.github_connection_events;
CREATE POLICY "allow_all_events" ON public.github_connection_events FOR ALL USING (true) WITH CHECK (true);
GRANT ALL ON TABLE public.github_connection_events TO anon, authenticated, service_role;

ALTER TABLE public.github_connection_tickets ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "allow_all_tickets" ON public.github_connection_tickets;
CREATE POLICY "allow_all_tickets" ON public.github_connection_tickets FOR ALL USING (true) WITH CHECK (true);
GRANT ALL ON TABLE public.github_connection_tickets TO anon, authenticated, service_role;

ALTER TABLE public.github_connection_sessions ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "allow_all_sessions" ON public.github_connection_sessions;
CREATE POLICY "allow_all_sessions" ON public.github_connection_sessions FOR ALL USING (true) WITH CHECK (true);
GRANT ALL ON TABLE public.github_connection_sessions TO anon, authenticated, service_role;

