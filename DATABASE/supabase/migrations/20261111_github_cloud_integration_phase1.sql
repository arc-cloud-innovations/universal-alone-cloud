-- ============================================================================
-- ALONE GitHub Cloud Integration & One-Time Authorization (Phase 1)
-- Supabase Cloud Migration Schema
-- Project: rikhxcqwtnljurvrulyv
-- ============================================================================

-- 1. GitHub App Installations Table
CREATE TABLE IF NOT EXISTS public.github_installations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    installation_id BIGINT UNIQUE NOT NULL,
    github_installation_id BIGINT,
    github_account_id BIGINT NOT NULL,
    github_account_login TEXT NOT NULL,
    account_type TEXT NOT NULL,
    github_account_type TEXT,
    status TEXT NOT NULL DEFAULT 'active',
    installation_status TEXT NOT NULL DEFAULT 'active',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_synced_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 2. User-to-Installation Association Table (Many-to-Many / Isolated)
CREATE TABLE IF NOT EXISTS public.github_user_installations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    installation_record_id UUID NOT NULL REFERENCES public.github_installations(id) ON DELETE CASCADE,
    installation_id UUID REFERENCES public.github_installations(id) ON DELETE CASCADE,
    connection_status TEXT NOT NULL DEFAULT 'connected',
    connected_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    disconnected_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE(user_id, installation_record_id)
);

-- 3. Authorized Repositories Table (Only User-Selected Repositories)
CREATE TABLE IF NOT EXISTS public.github_repositories (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    installation_record_id UUID NOT NULL REFERENCES public.github_installations(id) ON DELETE CASCADE,
    installation_id UUID REFERENCES public.github_installations(id) ON DELETE CASCADE,
    repository_id BIGINT NOT NULL,
    github_repository_id BIGINT,
    owner TEXT NOT NULL,
    repository_name TEXT NOT NULL,
    full_name TEXT NOT NULL,
    default_branch TEXT DEFAULT 'main',
    is_private BOOLEAN DEFAULT FALSE,
    private BOOLEAN DEFAULT FALSE,
    is_selected BOOLEAN DEFAULT TRUE,
    repository_status TEXT NOT NULL DEFAULT 'active',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_synced_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE(installation_record_id, repository_id)
);

-- 4. Single-Use CSRF Installation Attempts Table
CREATE TABLE IF NOT EXISTS public.github_installation_attempts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    state_hash TEXT NOT NULL UNIQUE,
    attempt_status TEXT NOT NULL DEFAULT 'pending',
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ,
    consumed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 5. Webhook Events Idempotency Ledger Table
CREATE TABLE IF NOT EXISTS public.github_webhook_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    delivery_id TEXT NOT NULL UNIQUE,
    github_delivery_id TEXT,
    event_type TEXT NOT NULL,
    processing_status TEXT NOT NULL DEFAULT 'processed',
    received_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    processed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 6. Short-Lived Single-Use Android Connection Tickets (Section 8 Return Flow)
CREATE TABLE IF NOT EXISTS public.github_connection_tickets (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    installation_id BIGINT NOT NULL,
    ticket_hash TEXT NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Enable Row Level Security (RLS) on all integration tables
ALTER TABLE public.github_installations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.github_user_installations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.github_repositories ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.github_installation_attempts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.github_webhook_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.github_connection_tickets ENABLE ROW LEVEL SECURITY;

-- Permissive public policies for authenticated access via service role or user JWT
DROP POLICY IF EXISTS "github_installations_public" ON public.github_installations;
CREATE POLICY "github_installations_public" ON public.github_installations FOR ALL USING (true);

DROP POLICY IF EXISTS "github_user_installations_public" ON public.github_user_installations;
CREATE POLICY "github_user_installations_public" ON public.github_user_installations FOR ALL USING (true);

DROP POLICY IF EXISTS "github_repositories_public" ON public.github_repositories;
CREATE POLICY "github_repositories_public" ON public.github_repositories FOR ALL USING (true);

DROP POLICY IF EXISTS "github_attempts_public" ON public.github_installation_attempts;
CREATE POLICY "github_attempts_public" ON public.github_installation_attempts FOR ALL USING (true);

DROP POLICY IF EXISTS "github_events_public" ON public.github_webhook_events;
CREATE POLICY "github_events_public" ON public.github_webhook_events FOR ALL USING (true);

DROP POLICY IF EXISTS "github_connection_tickets_public" ON public.github_connection_tickets;
CREATE POLICY "github_connection_tickets_public" ON public.github_connection_tickets FOR ALL USING (true);
