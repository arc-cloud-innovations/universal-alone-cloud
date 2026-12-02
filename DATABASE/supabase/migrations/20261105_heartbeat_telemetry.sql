-- Migration: 20261105_heartbeat_telemetry.sql
-- Enables continuous telemetry reporting (battery, uptime, memory, power state)
-- and cloud task execution for macOS agent even when laptop lid is closed or asleep.

DROP FUNCTION IF EXISTS public.heartbeat_device(TEXT);
DROP FUNCTION IF EXISTS public.heartbeat_device(TEXT, UUID);
DROP FUNCTION IF EXISTS public.heartbeat_device(TEXT, UUID, JSONB);

CREATE OR REPLACE FUNCTION public.heartbeat_device(
    p_device_id TEXT,
    p_user_id UUID DEFAULT NULL,
    p_metadata JSONB DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions, pg_temp
AS $$
DECLARE
    v_user_id UUID;
    v_status TEXT;
    v_current_meta JSONB;
BEGIN
    v_user_id := COALESCE(auth.uid(), p_user_id);
    IF v_user_id IS NULL THEN
        RETURN jsonb_build_object('error', 'unauthenticated');
    END IF;

    -- Fetch current metadata
    SELECT metadata INTO v_current_meta
    FROM public.authorized_devices
    WHERE user_id = v_user_id AND device_id = p_device_id;

    -- Merge metadata if provided
    IF p_metadata IS NOT NULL THEN
        v_current_meta := COALESCE(v_current_meta, '{}'::jsonb) || p_metadata;
    END IF;

    UPDATE public.authorized_devices
    SET 
        last_seen_at = NOW(),
        metadata = COALESCE(v_current_meta, metadata, '{}'::jsonb)
    WHERE user_id = v_user_id AND device_id = p_device_id
    RETURNING authorization_status INTO v_status;

    RETURN jsonb_build_object(
        'status', COALESCE(v_status, 'not_registered'),
        'last_seen', NOW(),
        'metadata_updated', (p_metadata IS NOT NULL)
    );
END;
$$;

GRANT EXECUTE ON FUNCTION public.heartbeat_device(TEXT, UUID, JSONB) TO authenticated, anon;

