-- ==============================================================================
-- ALONE AI ASSISTANT — Authorized Devices, Device Enrollment & Security Registry
-- Migration: 20261028_authorized_devices_and_enrollment.sql
-- ==============================================================================

-- Enable pgcrypto for cryptographic hashing if not enabled
CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- 1. Create public.authorized_devices table
CREATE TABLE IF NOT EXISTS public.authorized_devices (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    device_id TEXT NOT NULL,
    device_name TEXT NOT NULL,
    platform TEXT NOT NULL CHECK (platform IN ('android', 'macos', 'windows', 'linux')),
    device_role TEXT NOT NULL DEFAULT 'agent' CHECK (device_role IN ('primary', 'agent')),
    authorization_status TEXT NOT NULL DEFAULT 'pending' CHECK (authorization_status IN ('pending', 'authorized', 'revoked', 'rejected')),
    approved_by_device_id TEXT,
    device_public_key TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    approved_at TIMESTAMPTZ,
    last_seen_at TIMESTAMPTZ DEFAULT NOW(),
    revoked_at TIMESTAMPTZ,
    metadata JSONB DEFAULT '{}'::jsonb,
    UNIQUE (user_id, device_id)
);

CREATE INDEX IF NOT EXISTS idx_authorized_devices_user ON public.authorized_devices (user_id);
CREATE INDEX IF NOT EXISTS idx_authorized_devices_status ON public.authorized_devices (user_id, authorization_status);
CREATE INDEX IF NOT EXISTS idx_authorized_devices_platform ON public.authorized_devices (user_id, platform);

-- 2. Create public.device_enrollment_requests table
CREATE TABLE IF NOT EXISTS public.device_enrollment_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    requesting_device_id TEXT NOT NULL,
    requesting_device_name TEXT NOT NULL,
    platform TEXT NOT NULL,
    target_primary_device_id TEXT,
    agent_code_hash TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'approved', 'rejected', 'expired', 'consumed')),
    expires_at TIMESTAMPTZ NOT NULL DEFAULT (NOW() + INTERVAL '15 minutes'),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    approved_at TIMESTAMPTZ,
    consumed_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_device_enrollment_user ON public.device_enrollment_requests (user_id);
CREATE INDEX IF NOT EXISTS idx_device_enrollment_req_device ON public.device_enrollment_requests (user_id, requesting_device_id);

-- 3. Create public.device_audit_logs table
CREATE TABLE IF NOT EXISTS public.device_audit_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    actor_device_id TEXT,
    target_device_id TEXT,
    action TEXT NOT NULL,
    status TEXT NOT NULL,
    details JSONB DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_device_audit_user ON public.device_audit_logs (user_id);

-- 4. Enable Row Level Security
ALTER TABLE public.authorized_devices ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.device_enrollment_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.device_audit_logs ENABLE ROW LEVEL SECURITY;

-- 5. RLS Policies
-- Users can only view records belonging to their own authenticated account
DROP POLICY IF EXISTS "Users can view their own devices" ON public.authorized_devices;
CREATE POLICY "Users can view their own devices"
    ON public.authorized_devices
    FOR SELECT
    TO authenticated
    USING (auth.uid() = user_id);

DROP POLICY IF EXISTS "Users can view their own enrollment requests" ON public.device_enrollment_requests;
CREATE POLICY "Users can view their own enrollment requests"
    ON public.device_enrollment_requests
    FOR SELECT
    TO authenticated
    USING (auth.uid() = user_id);

DROP POLICY IF EXISTS "Users can view their own audit logs" ON public.device_audit_logs;
CREATE POLICY "Users can view their own audit logs"
    ON public.device_audit_logs
    FOR SELECT
    TO authenticated
    USING (auth.uid() = user_id);

-- Revoke direct mutation permissions from clients (all updates pass through trusted SECURITY DEFINER functions)
REVOKE INSERT, UPDATE, DELETE ON public.authorized_devices FROM anon, authenticated;
REVOKE INSERT, UPDATE, DELETE ON public.device_enrollment_requests FROM anon, authenticated;
REVOKE INSERT, UPDATE, DELETE ON public.device_audit_logs FROM anon, authenticated;

GRANT SELECT ON public.authorized_devices TO authenticated;
GRANT SELECT ON public.device_enrollment_requests TO authenticated;
GRANT SELECT ON public.device_audit_logs TO authenticated;

GRANT ALL ON public.authorized_devices TO service_role;
GRANT ALL ON public.device_enrollment_requests TO service_role;
GRANT ALL ON public.device_audit_logs TO service_role;

-- 6. Trusted Backend Functions (SECURITY DEFINER with strict search_path)

DROP FUNCTION IF EXISTS public.register_device(TEXT, TEXT, TEXT, TEXT, TEXT, JSONB);
DROP FUNCTION IF EXISTS public.register_device(TEXT, TEXT, TEXT, TEXT, TEXT, JSONB, UUID);
DROP FUNCTION IF EXISTS public.request_device_enrollment(TEXT, TEXT, TEXT, TEXT, TEXT);
DROP FUNCTION IF EXISTS public.request_device_enrollment(TEXT, TEXT, TEXT, TEXT, TEXT, UUID);
DROP FUNCTION IF EXISTS public.approve_device_enrollment(TEXT, TEXT);
DROP FUNCTION IF EXISTS public.approve_device_enrollment(TEXT, TEXT, UUID);
DROP FUNCTION IF EXISTS public.reject_device_enrollment(TEXT, TEXT);
DROP FUNCTION IF EXISTS public.reject_device_enrollment(TEXT, TEXT, UUID);
DROP FUNCTION IF EXISTS public.revoke_device_authorization(TEXT, TEXT);
DROP FUNCTION IF EXISTS public.revoke_device_authorization(TEXT, TEXT, UUID);
DROP FUNCTION IF EXISTS public.get_device_authorization_status(TEXT);
DROP FUNCTION IF EXISTS public.get_device_authorization_status(TEXT, UUID);
DROP FUNCTION IF EXISTS public.heartbeat_device(TEXT);
DROP FUNCTION IF EXISTS public.heartbeat_device(TEXT, UUID);
DROP FUNCTION IF EXISTS public.get_user_authorized_devices(UUID);
DROP FUNCTION IF EXISTS public.get_user_pending_enrollments(UUID);

-- Function 6A: Register or update device
CREATE OR REPLACE FUNCTION public.register_device(
    p_device_id TEXT,
    p_device_name TEXT,
    p_platform TEXT,
    p_device_role TEXT DEFAULT 'agent',
    p_public_key TEXT DEFAULT NULL,
    p_metadata JSONB DEFAULT '{}'::jsonb,
    p_user_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions, pg_temp
AS $$
DECLARE
    v_user_id UUID;
    v_clean_platform TEXT;
    v_clean_role TEXT;
    v_existing_primary_id TEXT;
    v_current_status TEXT;
    v_result RECORD;
BEGIN
    v_user_id := COALESCE(auth.uid(), p_user_id);
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    v_clean_platform := LOWER(TRIM(p_platform));
    IF v_clean_platform NOT IN ('android', 'macos', 'windows', 'linux') THEN
        RAISE EXCEPTION 'Invalid platform: %', p_platform;
    END IF;

    v_clean_role := LOWER(TRIM(p_device_role));
    IF v_clean_role NOT IN ('primary', 'agent') THEN
        v_clean_role := 'agent';
    END IF;

    -- Check if an active primary device already exists for this user
    SELECT device_id INTO v_existing_primary_id
    FROM public.authorized_devices
    WHERE user_id = v_user_id
      AND device_role = 'primary'
      AND authorization_status = 'authorized'
    LIMIT 1;

    -- Primary invariant: Only the first Android device can register as primary, or re-confirm existing
    IF v_clean_role = 'primary' THEN
        IF v_clean_platform <> 'android' THEN
            v_clean_role := 'agent';
        ELSIF v_existing_primary_id IS NOT NULL AND v_existing_primary_id <> p_device_id THEN
            -- Another device is already primary; demote this client request to agent
            v_clean_role := 'agent';
        END IF;
    END IF;

    -- Check current device status if exists
    SELECT authorization_status INTO v_current_status
    FROM public.authorized_devices
    WHERE user_id = v_user_id AND device_id = p_device_id;

    -- Determine initial authorization status:
    -- If device is primary Android -> authorized
    -- If already authorized -> keep authorized
    -- Otherwise -> pending
    IF v_clean_role = 'primary' AND v_clean_platform = 'android' THEN
        v_current_status := 'authorized';
    ELSIF v_current_status IS NULL OR v_current_status = 'rejected' THEN
        v_current_status := 'pending';
    END IF;

    INSERT INTO public.authorized_devices (
        user_id,
        device_id,
        device_name,
        platform,
        device_role,
        authorization_status,
        device_public_key,
        last_seen_at,
        metadata,
        approved_at
    )
    VALUES (
        v_user_id,
        p_device_id,
        p_device_name,
        v_clean_platform,
        v_clean_role,
        v_current_status,
        p_public_key,
        NOW(),
        COALESCE(p_metadata, '{}'::jsonb),
        CASE WHEN v_current_status = 'authorized' THEN NOW() ELSE NULL END
    )
    ON CONFLICT (user_id, device_id) DO UPDATE
    SET
        device_name = EXCLUDED.device_name,
        platform = EXCLUDED.platform,
        last_seen_at = NOW(),
        metadata = COALESCE(EXCLUDED.metadata, public.authorized_devices.metadata),
        device_public_key = COALESCE(EXCLUDED.device_public_key, public.authorized_devices.device_public_key)
    RETURNING * INTO v_result;

    -- Record audit log
    INSERT INTO public.device_audit_logs (user_id, actor_device_id, target_device_id, action, status, details)
    VALUES (
        v_user_id,
        p_device_id,
        p_device_id,
        'device_registered',
        'success',
        jsonb_build_object('platform', v_clean_platform, 'role', v_clean_role, 'status', v_result.authorization_status)
    );

    RETURN to_jsonb(v_result);
END;
$$;

-- Function 6B: Request device enrollment (macOS / Agent)
CREATE OR REPLACE FUNCTION public.request_device_enrollment(
    p_device_id TEXT,
    p_device_name TEXT,
    p_platform TEXT,
    p_agent_code TEXT,
    p_public_key TEXT DEFAULT NULL,
    p_user_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions, pg_temp
AS $$
DECLARE
    v_user_id UUID;
    v_code_hash TEXT;
    v_target_primary TEXT;
    v_request_id UUID;
BEGIN
    v_user_id := COALESCE(auth.uid(), p_user_id);
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    -- 1. Ensure device is registered in authorized_devices as pending
    PERFORM public.register_device(
        p_device_id := p_device_id,
        p_device_name := p_device_name,
        p_platform := p_platform,
        p_device_role := 'agent',
        p_public_key := p_public_key,
        p_user_id := v_user_id
    );

    -- 2. Find primary Android device
    SELECT device_id INTO v_target_primary
    FROM public.authorized_devices
    WHERE user_id = v_user_id AND device_role = 'primary' AND authorization_status = 'authorized'
    LIMIT 1;

    -- Hash the Agent Code
    v_code_hash := encode(sha256(p_agent_code::bytea), 'hex');

    -- Expire previous pending requests for this device
    UPDATE public.device_enrollment_requests
    SET status = 'expired'
    WHERE user_id = v_user_id
      AND requesting_device_id = p_device_id
      AND status = 'pending';

    -- Insert fresh enrollment request
    INSERT INTO public.device_enrollment_requests (
        user_id,
        requesting_device_id,
        requesting_device_name,
        platform,
        target_primary_device_id,
        agent_code_hash,
        status,
        expires_at
    )
    VALUES (
        v_user_id,
        p_device_id,
        p_device_name,
        LOWER(TRIM(p_platform)),
        v_target_primary,
        v_code_hash,
        'pending',
        NOW() + INTERVAL '15 minutes'
    )
    RETURNING id INTO v_request_id;

    -- Record audit log
    INSERT INTO public.device_audit_logs (user_id, actor_device_id, target_device_id, action, status, details)
    VALUES (
        v_user_id,
        p_device_id,
        v_target_primary,
        'enrollment_requested',
        'success',
        jsonb_build_object('platform', p_platform, 'agent_code_hash_prefix', SUBSTRING(v_code_hash FROM 1 FOR 8))
    );

    RETURN jsonb_build_object(
        'request_id', v_request_id,
        'status', 'pending',
        'target_primary', v_target_primary
    );
END;
$$;

-- Function 6C: Approve device enrollment (Called by Android Primary Brain)
CREATE OR REPLACE FUNCTION public.approve_device_enrollment(
    p_requesting_device_id TEXT,
    p_approver_device_id TEXT,
    p_user_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions, pg_temp
AS $$
DECLARE
    v_user_id UUID;
    v_is_primary BOOLEAN;
    v_updated_dev RECORD;
BEGIN
    v_user_id := COALESCE(auth.uid(), p_user_id);
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    -- Verify that the approver is an authorized primary device for this user
    SELECT EXISTS (
        SELECT 1 FROM public.authorized_devices
        WHERE user_id = v_user_id
          AND device_id = p_approver_device_id
          AND device_role = 'primary'
          AND authorization_status = 'authorized'
    ) INTO v_is_primary;

    IF NOT v_is_primary THEN
        RAISE EXCEPTION 'Only the primary authorized Android ALONE Brain can approve device enrollment';
    END IF;

    -- 1. Atomically authorize the device
    UPDATE public.authorized_devices
    SET
        authorization_status = 'authorized',
        approved_by_device_id = p_approver_device_id,
        approved_at = NOW(),
        revoked_at = NULL,
        last_seen_at = NOW()
    WHERE user_id = v_user_id
      AND device_id = p_requesting_device_id
    RETURNING * INTO v_updated_dev;

    IF v_updated_dev.id IS NULL THEN
        RAISE EXCEPTION 'Target requesting device not found';
    END IF;

    -- 2. Consume enrollment request
    UPDATE public.device_enrollment_requests
    SET
        status = 'consumed',
        approved_at = NOW(),
        consumed_at = NOW()
    WHERE user_id = v_user_id
      AND requesting_device_id = p_requesting_device_id
      AND status = 'pending';

    -- 3. Write audit log
    INSERT INTO public.device_audit_logs (user_id, actor_device_id, target_device_id, action, status, details)
    VALUES (
        v_user_id,
        p_approver_device_id,
        p_requesting_device_id,
        'device_approved',
        'success',
        jsonb_build_object('platform', v_updated_dev.platform, 'device_name', v_updated_dev.device_name)
    );

    RETURN to_jsonb(v_updated_dev);
END;
$$;

-- Function 6D: Reject device enrollment
CREATE OR REPLACE FUNCTION public.reject_device_enrollment(
    p_requesting_device_id TEXT,
    p_approver_device_id TEXT,
    p_user_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions, pg_temp
AS $$
DECLARE
    v_user_id UUID;
BEGIN
    v_user_id := COALESCE(auth.uid(), p_user_id);
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    UPDATE public.authorized_devices
    SET authorization_status = 'rejected'
    WHERE user_id = v_user_id AND device_id = p_requesting_device_id;

    UPDATE public.device_enrollment_requests
    SET status = 'rejected'
    WHERE user_id = v_user_id AND requesting_device_id = p_requesting_device_id AND status = 'pending';

    INSERT INTO public.device_audit_logs (user_id, actor_device_id, target_device_id, action, status, details)
    VALUES (v_user_id, p_approver_device_id, p_requesting_device_id, 'device_rejected', 'success', '{}'::jsonb);

    RETURN jsonb_build_object('status', 'rejected');
END;
$$;

-- Function 6E: Revoke device authorization (Called by Android Primary Brain)
CREATE OR REPLACE FUNCTION public.revoke_device_authorization(
    p_target_device_id TEXT,
    p_actor_device_id TEXT,
    p_user_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions, pg_temp
AS $$
DECLARE
    v_user_id UUID;
    v_is_primary BOOLEAN;
BEGIN
    v_user_id := COALESCE(auth.uid(), p_user_id);
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    SELECT EXISTS (
        SELECT 1 FROM public.authorized_devices
        WHERE user_id = v_user_id
          AND device_id = p_actor_device_id
          AND device_role = 'primary'
          AND authorization_status = 'authorized'
    ) INTO v_is_primary;

    IF NOT v_is_primary THEN
        RAISE EXCEPTION 'Only the primary Android ALONE Brain has permission to revoke device authorization';
    END IF;

    UPDATE public.authorized_devices
    SET
        authorization_status = 'revoked',
        revoked_at = NOW()
    WHERE user_id = v_user_id AND device_id = p_target_device_id;

    INSERT INTO public.device_audit_logs (user_id, actor_device_id, target_device_id, action, status, details)
    VALUES (
        v_user_id,
        p_actor_device_id,
        p_target_device_id,
        'device_revoked',
        'success',
        jsonb_build_object('timestamp', NOW())
    );

    RETURN jsonb_build_object('status', 'revoked', 'device_id', p_target_device_id);
END;
$$;

-- Function 6F: Query device authorization status
CREATE OR REPLACE FUNCTION public.get_device_authorization_status(
    p_device_id TEXT,
    p_user_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions, pg_temp
AS $$
DECLARE
    v_user_id UUID;
    v_record RECORD;
BEGIN
    v_user_id := COALESCE(auth.uid(), p_user_id);
    IF v_user_id IS NULL THEN
        RETURN jsonb_build_object('status', 'unauthenticated');
    END IF;

    SELECT * INTO v_record
    FROM public.authorized_devices
    WHERE user_id = v_user_id AND device_id = p_device_id;

    IF v_record.id IS NULL THEN
        RETURN jsonb_build_object('status', 'not_registered');
    END IF;

    RETURN jsonb_build_object(
        'status', v_record.authorization_status,
        'role', v_record.device_role,
        'platform', v_record.platform,
        'device_name', v_record.device_name,
        'approved_by', v_record.approved_by_device_id,
        'approved_at', v_record.approved_at,
        'revoked_at', v_record.revoked_at
    );
END;
$$;

-- Function 6G: Authenticated device heartbeat
CREATE OR REPLACE FUNCTION public.heartbeat_device(
    p_device_id TEXT,
    p_user_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions, pg_temp
AS $$
DECLARE
    v_user_id UUID;
    v_status TEXT;
BEGIN
    v_user_id := COALESCE(auth.uid(), p_user_id);
    IF v_user_id IS NULL THEN
        RETURN jsonb_build_object('error', 'unauthenticated');
    END IF;

    UPDATE public.authorized_devices
    SET last_seen_at = NOW()
    WHERE user_id = v_user_id AND device_id = p_device_id
    RETURNING authorization_status INTO v_status;

    RETURN jsonb_build_object(
        'status', COALESCE(v_status, 'not_registered'),
        'last_seen', NOW()
    );
END;
$$;

-- Function 6H: Fetch all user authorized devices
CREATE OR REPLACE FUNCTION public.get_user_authorized_devices(
    p_user_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions, pg_temp
AS $$
DECLARE
    v_user_id UUID;
    v_devices JSONB;
BEGIN
    v_user_id := COALESCE(auth.uid(), p_user_id);
    IF v_user_id IS NULL THEN
        RETURN '[]'::jsonb;
    END IF;

    SELECT jsonb_agg(to_jsonb(d)) INTO v_devices
    FROM (
        SELECT * FROM public.authorized_devices
        WHERE user_id = v_user_id
        ORDER BY created_at DESC
    ) d;

    RETURN COALESCE(v_devices, '[]'::jsonb);
END;
$$;

-- Function 6I: Fetch user pending enrollments
CREATE OR REPLACE FUNCTION public.get_user_pending_enrollments(
    p_user_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions, pg_temp
AS $$
DECLARE
    v_user_id UUID;
    v_reqs JSONB;
BEGIN
    v_user_id := COALESCE(auth.uid(), p_user_id);
    IF v_user_id IS NULL THEN
        RETURN '[]'::jsonb;
    END IF;

    SELECT jsonb_agg(to_jsonb(r)) INTO v_reqs
    FROM (
        SELECT * FROM public.device_enrollment_requests
        WHERE user_id = v_user_id AND status = 'pending'
        ORDER BY created_at DESC
    ) r;

    RETURN COALESCE(v_reqs, '[]'::jsonb);
END;
$$;

-- Grant execution to authenticated users
GRANT EXECUTE ON FUNCTION public.register_device TO authenticated;
GRANT EXECUTE ON FUNCTION public.request_device_enrollment TO authenticated;
GRANT EXECUTE ON FUNCTION public.approve_device_enrollment TO authenticated;
GRANT EXECUTE ON FUNCTION public.reject_device_enrollment TO authenticated;
GRANT EXECUTE ON FUNCTION public.revoke_device_authorization TO authenticated;
GRANT EXECUTE ON FUNCTION public.get_device_authorization_status TO authenticated;
GRANT EXECUTE ON FUNCTION public.heartbeat_device TO authenticated;
