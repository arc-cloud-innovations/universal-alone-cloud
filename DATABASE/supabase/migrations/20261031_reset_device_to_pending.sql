-- Migration: 20261030115000_reset_device_to_pending.sql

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
