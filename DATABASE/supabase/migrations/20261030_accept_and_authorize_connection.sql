-- Migration: 20261030_accept_and_authorize_connection.sql
-- Function to allow macOS user to accept connection from Android ALONE Brain,
-- saving both the Android device and macOS agent as authorized in authorized_devices.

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

    -- 4. Audit Log
    INSERT INTO public.device_audit_logs (user_id, actor_device_id, target_device_id, action, status, details)
    VALUES (
        v_user_id,
        p_mac_device_id,
        p_android_device_id,
        'device_connection_accepted',
        'success',
        jsonb_build_object(
            'mac_device_id', p_mac_device_id,
            'android_device_id', p_android_device_id,
            'android_device_name', p_android_device_name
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

-- Function: reset_device_to_pending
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
BEGIN
    v_user_id := COALESCE(auth.uid(), p_user_id);
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    UPDATE public.authorized_devices
    SET
        authorization_status = 'pending',
        approved_at = NULL,
        approved_by_device_id = NULL
    WHERE user_id = v_user_id
      AND device_id = p_device_id;

    RETURN jsonb_build_object('status', 'pending', 'device_id', p_device_id);
END;
$$;

GRANT EXECUTE ON FUNCTION public.reset_device_to_pending(TEXT, UUID) TO authenticated, anon;
