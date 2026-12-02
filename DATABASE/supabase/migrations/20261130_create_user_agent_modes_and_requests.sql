-- ==============================================================================
-- ALONE AI Engine: User Agent Modes & Mode Switch Requests
-- Migration: 20261130_create_user_agent_modes_and_requests.sql
-- Description:
--   1. Creates `public.user_agent_modes` to store the active control mode (GENERAL vs GITHUB)
--      and preferences for each user.
--   2. Creates `public.alone_mode_requests` to log and analyze mode switch requests
--      initiated by the user (manual UI toggle or natural language prompt).
--   3. Provides RLS policies and an atomic RPC `switch_alone_mode` for seamless updates.
-- ==============================================================================

-- 1. Create table `public.user_agent_modes`
CREATE TABLE IF NOT EXISTS public.user_agent_modes (
    user_id UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    active_mode TEXT NOT NULL DEFAULT 'GENERAL' CHECK (active_mode IN ('GENERAL', 'GITHUB')),
    github_control_enabled BOOLEAN NOT NULL DEFAULT false,
    auto_switch_enabled BOOLEAN NOT NULL DEFAULT true,
    last_switch_reason TEXT DEFAULT 'Initial initialization',
    last_switched_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()),
    created_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now())
);

-- Enable RLS
ALTER TABLE public.user_agent_modes ENABLE ROW LEVEL SECURITY;

-- RLS Policies for `user_agent_modes`
DO $$
BEGIN
    DROP POLICY IF EXISTS "Users can view their own agent mode" ON public.user_agent_modes;
    DROP POLICY IF EXISTS "Users can insert their own agent mode" ON public.user_agent_modes;
    DROP POLICY IF EXISTS "Users can update their own agent mode" ON public.user_agent_modes;
END $$;

CREATE POLICY "Users can view their own agent mode"
    ON public.user_agent_modes
    FOR SELECT
    USING (auth.uid() = user_id);

CREATE POLICY "Users can insert their own agent mode"
    ON public.user_agent_modes
    FOR INSERT
    WITH CHECK (auth.uid() = user_id);

CREATE POLICY "Users can update their own agent mode"
    ON public.user_agent_modes
    FOR UPDATE
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

-- 2. Create table `public.alone_mode_requests`
CREATE TABLE IF NOT EXISTS public.alone_mode_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    raw_user_prompt TEXT,
    requested_mode TEXT NOT NULL CHECK (requested_mode IN ('GENERAL', 'GITHUB')),
    switch_reason TEXT,
    confidence REAL DEFAULT 1.0,
    created_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now())
);

-- Index for fast user history queries
CREATE INDEX IF NOT EXISTS idx_alone_mode_requests_user_id ON public.alone_mode_requests(user_id, created_at DESC);

-- Enable RLS
ALTER TABLE public.alone_mode_requests ENABLE ROW LEVEL SECURITY;

-- RLS Policies for `alone_mode_requests`
DO $$
BEGIN
    DROP POLICY IF EXISTS "Users can view their own mode requests" ON public.alone_mode_requests;
    DROP POLICY IF EXISTS "Users can log their own mode requests" ON public.alone_mode_requests;
END $$;

CREATE POLICY "Users can view their own mode requests"
    ON public.alone_mode_requests
    FOR SELECT
    USING (auth.uid() = user_id);

CREATE POLICY "Users can log their own mode requests"
    ON public.alone_mode_requests
    FOR INSERT
    WITH CHECK (auth.uid() = user_id);

-- 3. Atomic RPC Function to switch modes and log user request
CREATE OR REPLACE FUNCTION public.switch_alone_mode(
    p_user_id UUID,
    p_mode TEXT,
    p_prompt TEXT DEFAULT NULL,
    p_reason TEXT DEFAULT 'User toggled mode'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_mode TEXT;
    v_result JSONB;
BEGIN
    -- Validate mode
    v_mode := upper(trim(p_mode));
    IF v_mode NOT IN ('GENERAL', 'GITHUB') THEN
        RAISE EXCEPTION 'Invalid mode: %. Must be GENERAL or GITHUB', p_mode;
    END IF;

    -- Upsert user_agent_modes
    INSERT INTO public.user_agent_modes (
        user_id,
        active_mode,
        github_control_enabled,
        last_switch_reason,
        last_switched_at,
        updated_at
    )
    VALUES (
        p_user_id,
        v_mode,
        (v_mode = 'GITHUB'),
        p_reason,
        timezone('utc'::text, now()),
        timezone('utc'::text, now())
    )
    ON CONFLICT (user_id) DO UPDATE SET
        active_mode = EXCLUDED.active_mode,
        github_control_enabled = (EXCLUDED.active_mode = 'GITHUB'),
        last_switch_reason = EXCLUDED.last_switch_reason,
        last_switched_at = timezone('utc'::text, now()),
        updated_at = timezone('utc'::text, now());

    -- Log the request event
    INSERT INTO public.alone_mode_requests (
        user_id,
        raw_user_prompt,
        requested_mode,
        switch_reason
    )
    VALUES (
        p_user_id,
        p_prompt,
        v_mode,
        p_reason
    );

    SELECT jsonb_build_object(
        'success', true,
        'user_id', p_user_id,
        'active_mode', v_mode,
        'github_control_enabled', (v_mode = 'GITHUB'),
        'timestamp', timezone('utc'::text, now())
    ) INTO v_result;

    RETURN v_result;
END;
$$;

