-- ==============================================================================
-- ALONE AI ASSISTANT — Upgrade & Hardening for device_audit_logs Table
-- Migration: 20261101_upgrade_device_audit_logs.sql
-- ==============================================================================

-- 1. Upgrade public.device_audit_logs table columns
ALTER TABLE public.device_audit_logs
    ADD COLUMN IF NOT EXISTS actor_platform TEXT,
    ADD COLUMN IF NOT EXISTS target_platform TEXT,
    ADD COLUMN IF NOT EXISTS event_category TEXT DEFAULT 'device_lifecycle',
    ADD COLUMN IF NOT EXISTS severity TEXT DEFAULT 'info',
    ADD COLUMN IF NOT EXISTS ip_address TEXT;

-- 2. Add severity check constraint if not already present
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'check_device_audit_logs_severity'
    ) THEN
        ALTER TABLE public.device_audit_logs
            ADD CONSTRAINT check_device_audit_logs_severity
            CHECK (severity IN ('info', 'notice', 'warning', 'critical'));
    END IF;
END $$;

-- 3. High-Performance Timeline & Filter Indexes
CREATE INDEX IF NOT EXISTS idx_device_audit_user_time
    ON public.device_audit_logs (user_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_device_audit_user_action
    ON public.device_audit_logs (user_id, action);

CREATE INDEX IF NOT EXISTS idx_device_audit_user_target
    ON public.device_audit_logs (user_id, target_device_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_device_audit_user_actor
    ON public.device_audit_logs (user_id, actor_device_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_device_audit_user_severity
    ON public.device_audit_logs (user_id, severity);

CREATE INDEX IF NOT EXISTS idx_device_audit_user_category
    ON public.device_audit_logs (user_id, event_category);

-- 4. Strictly Enforce Immutability (Append-Only Audit Trail)
CREATE OR REPLACE FUNCTION public.prevent_audit_log_tampering()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
BEGIN
    RAISE EXCEPTION 'device_audit_logs records are strictly immutable and cannot be updated or deleted.';
END;
$$;

DROP TRIGGER IF EXISTS trg_protect_device_audit_logs ON public.device_audit_logs;
CREATE TRIGGER trg_protect_device_audit_logs
    BEFORE UPDATE OR DELETE ON public.device_audit_logs
    FOR EACH ROW
    EXECUTE FUNCTION public.prevent_audit_log_tampering();

-- 5. Upgrade Function: reset_device_to_pending with Full Audit Logging
DROP FUNCTION IF EXISTS public.reset_device_to_pending(TEXT, UUID);

CREATE OR REPLACE FUNCTION public.reset_device_to_pending(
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
    v_device RECORD;
BEGIN
    v_user_id := COALESCE(auth.uid(), p_user_id);
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    SELECT * INTO v_device
    FROM public.authorized_devices
    WHERE user_id = v_user_id AND device_id = p_device_id;

    UPDATE public.authorized_devices
    SET
        authorization_status = 'pending',
        approved_at = NULL,
        approved_by_device_id = NULL
    WHERE user_id = v_user_id
      AND device_id = p_device_id;

    -- Record in device_audit_logs
    INSERT INTO public.device_audit_logs (
        user_id,
        actor_device_id,
        target_device_id,
        actor_platform,
        target_platform,
        action,
        status,
        event_category,
        severity,
        details
    ) VALUES (
        v_user_id,
        p_device_id,
        p_device_id,
        COALESCE(v_device.platform, 'macos'),
        COALESCE(v_device.platform, 'macos'),
        'device_reset_pending',
        'success',
        'pairing',
        'info',
        jsonb_build_object(
            'device_id', p_device_id,
            'previous_status', COALESCE(v_device.authorization_status, 'unknown'),
            'reset_at', NOW(),
            'reason', 'Session reset for fresh pairing connection'
        )
    );

    RETURN jsonb_build_object(
        'status', 'pending',
        'device_id', p_device_id,
        'user_id', v_user_id
    );
END;
$$;

GRANT EXECUTE ON FUNCTION public.reset_device_to_pending(TEXT, UUID) TO authenticated, anon;

-- 6. Upgrade Function: accept_and_authorize_connection with Comprehensive Audit Logging
DROP FUNCTION IF EXISTS public.accept_and_authorize_connection(TEXT, TEXT, TEXT, UUID);

CREATE OR REPLACE FUNCTION public.accept_and_authorize_connection(
    p_mac_device_id TEXT,
    p_android_device_id TEXT,
    p_android_device_name TEXT DEFAULT 'Android ALONE Brain',
    p_user_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions, pg_temp
AS $$
DECLARE
    v_user_id UUID;
    v_mac RECORD;
    v_android RECORD;
BEGIN
    v_user_id := COALESCE(auth.uid(), p_user_id);
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    -- 1. Upsert Android device as primary authorized device
    INSERT INTO public.authorized_devices (
        user_id,
        device_id,
        device_name,
        platform,
        device_role,
        authorization_status,
        approved_at,
        last_seen_at,
        metadata
    ) VALUES (
        v_user_id,
        p_android_device_id,
        COALESCE(NULLIF(p_android_device_name, ''), 'Android ALONE Brain'),
        'android',
        'primary',
        'authorized',
        NOW(),
        NOW(),
        jsonb_build_object('bound_at', NOW(), 'paired_via', 'qr_handshake')
    )
    ON CONFLICT (user_id, device_id) DO UPDATE
    SET
        device_name = COALESCE(NULLIF(p_android_device_name, ''), authorized_devices.device_name),
        device_role = 'primary',
        authorization_status = 'authorized',
        approved_at = NOW(),
        last_seen_at = NOW(),
        revoked_at = NULL
    RETURNING * INTO v_android;

    -- 2. Authorize the macOS agent device
    UPDATE public.authorized_devices
    SET
        authorization_status = 'authorized',
        approved_by_device_id = p_android_device_id,
        approved_at = NOW(),
        revoked_at = NULL,
        last_seen_at = NOW()
    WHERE user_id = v_user_id
      AND device_id = p_mac_device_id
    RETURNING * INTO v_mac;

    IF v_mac.id IS NULL THEN
        INSERT INTO public.authorized_devices (
            user_id,
            device_id,
            device_name,
            platform,
            device_role,
            authorization_status,
            approved_by_device_id,
            approved_at,
            last_seen_at
        ) VALUES (
            v_user_id,
            p_mac_device_id,
            'ALONE macOS Agent',
            'macos',
            'agent',
            'authorized',
            p_android_device_id,
            NOW(),
            NOW()
        )
        RETURNING * INTO v_mac;
    END IF;

    -- 3. Consume any pending enrollment requests
    UPDATE public.device_enrollment_requests
    SET
        status = 'consumed',
        approved_at = NOW(),
        consumed_at = NOW()
    WHERE user_id = v_user_id
      AND requesting_device_id = p_mac_device_id
      AND status = 'pending';

    -- 4. Record Enhanced Audit Log Entry
    INSERT INTO public.device_audit_logs (
        user_id,
        actor_device_id,
        target_device_id,
        actor_platform,
        target_platform,
        action,
        status,
        event_category,
        severity,
        details
    ) VALUES (
        v_user_id,
        p_mac_device_id,
        p_android_device_id,
        'macos',
        'android',
        'device_connection_accepted',
        'success',
        'pairing',
        'info',
        jsonb_build_object(
            'mac_device_id', p_mac_device_id,
            'android_device_id', p_android_device_id,
            'android_device_name', v_android.device_name,
            'mac_role', 'agent',
            'android_role', 'primary',
            'paired_at', NOW()
        )
    );

    RETURN jsonb_build_object(
        'status', 'authorized',
        'mac_device_id', p_mac_device_id,
        'android_device_id', p_android_device_id,
        'android_device_name', v_android.device_name,
        'approved_at', NOW()
    );
END;
$$;

GRANT EXECUTE ON FUNCTION public.accept_and_authorize_connection(TEXT, TEXT, TEXT, UUID) TO authenticated, anon;

-- 7. New Trusted RPC: log_device_security_event
-- Enables authorized devices to safely record events into device_audit_logs without direct table mutation rights.
DROP FUNCTION IF EXISTS public.log_device_security_event(TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, JSONB, TEXT, UUID);

CREATE OR REPLACE FUNCTION public.log_device_security_event(
    p_action TEXT,
    p_status TEXT DEFAULT 'success',
    p_actor_device_id TEXT DEFAULT NULL,
    p_target_device_id TEXT DEFAULT NULL,
    p_actor_platform TEXT DEFAULT NULL,
    p_target_platform TEXT DEFAULT NULL,
    p_event_category TEXT DEFAULT 'device_lifecycle',
    p_severity TEXT DEFAULT 'info',
    p_details JSONB DEFAULT '{}'::jsonb,
    p_ip_address TEXT DEFAULT NULL,
    p_user_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions, pg_temp
AS $$
DECLARE
    v_user_id UUID;
    v_log_id UUID;
    v_clean_severity TEXT;
BEGIN
    v_user_id := COALESCE(auth.uid(), p_user_id);
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    v_clean_severity := LOWER(TRIM(COALESCE(p_severity, 'info')));
    IF v_clean_severity NOT IN ('info', 'notice', 'warning', 'critical') THEN
        v_clean_severity := 'info';
    END IF;

    INSERT INTO public.device_audit_logs (
        user_id,
        actor_device_id,
        target_device_id,
        actor_platform,
        target_platform,
        action,
        status,
        event_category,
        severity,
        ip_address,
        details
    ) VALUES (
        v_user_id,
        p_actor_device_id,
        p_target_device_id,
        p_actor_platform,
        p_target_platform,
        p_action,
        COALESCE(p_status, 'success'),
        COALESCE(p_event_category, 'device_lifecycle'),
        v_clean_severity,
        p_ip_address,
        COALESCE(p_details, '{}'::jsonb)
    )
    RETURNING id INTO v_log_id;

    RETURN jsonb_build_object(
        'success', true,
        'log_id', v_log_id,
        'action', p_action,
        'severity', v_clean_severity,
        'created_at', NOW()
    );
END;
$$;

GRANT EXECUTE ON FUNCTION public.log_device_security_event(TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, JSONB, TEXT, UUID) TO authenticated, anon;

-- 8. New Trusted RPC: get_device_audit_logs
-- Provides authenticated clients a paginated, filtered audit history.
DROP FUNCTION IF EXISTS public.get_device_audit_logs(INT, INT, TEXT, TEXT, TEXT, TEXT, UUID);

CREATE OR REPLACE FUNCTION public.get_device_audit_logs(
    p_limit INT DEFAULT 50,
    p_offset INT DEFAULT 0,
    p_action TEXT DEFAULT NULL,
    p_device_id TEXT DEFAULT NULL,
    p_severity TEXT DEFAULT NULL,
    p_category TEXT DEFAULT NULL,
    p_user_id UUID DEFAULT NULL
)
RETURNS TABLE (
    id UUID,
    user_id UUID,
    actor_device_id TEXT,
    actor_platform TEXT,
    target_device_id TEXT,
    target_platform TEXT,
    action TEXT,
    status TEXT,
    severity TEXT,
    event_category TEXT,
    ip_address TEXT,
    details JSONB,
    created_at TIMESTAMPTZ
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions, pg_temp
AS $$
DECLARE
    v_user_id UUID;
    v_effective_limit INT;
    v_effective_offset INT;
BEGIN
    v_user_id := COALESCE(auth.uid(), p_user_id);
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    v_effective_limit := LEAST(GREATEST(COALESCE(p_limit, 50), 1), 100);
    v_effective_offset := GREATEST(COALESCE(p_offset, 0), 0);

    RETURN QUERY
    SELECT
        a.id,
        a.user_id,
        a.actor_device_id,
        a.actor_platform,
        a.target_device_id,
        a.target_platform,
        a.action,
        a.status,
        a.severity,
        a.event_category,
        a.ip_address,
        a.details,
        a.created_at
    FROM public.device_audit_logs a
    WHERE a.user_id = v_user_id
      AND (p_action IS NULL OR a.action = p_action)
      AND (p_device_id IS NULL OR a.actor_device_id = p_device_id OR a.target_device_id = p_device_id)
      AND (p_severity IS NULL OR a.severity = p_severity)
      AND (p_category IS NULL OR a.event_category = p_category)
    ORDER BY a.created_at DESC
    LIMIT v_effective_limit
    OFFSET v_effective_offset;
END;
$$;

GRANT EXECUTE ON FUNCTION public.get_device_audit_logs(INT, INT, TEXT, TEXT, TEXT, TEXT, UUID) TO authenticated, anon;

