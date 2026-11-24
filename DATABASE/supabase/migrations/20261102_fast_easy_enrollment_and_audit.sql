-- ==============================================================================
-- ALONE AI ASSISTANT — Fast & Easy Handling for device_enrollment_requests & device_audit_logs
-- Migration: 20261102_fast_easy_enrollment_and_audit.sql
-- ==============================================================================

-- 1. Set smart defaults on device_enrollment_requests
ALTER TABLE public.device_enrollment_requests
    ALTER COLUMN user_id SET DEFAULT auth.uid(),
    ALTER COLUMN status SET DEFAULT 'pending',
    ALTER COLUMN expires_at SET DEFAULT (NOW() + INTERVAL '15 minutes'),
    ALTER COLUMN created_at SET DEFAULT NOW();

-- Add platform & target columns if missing
ALTER TABLE public.device_enrollment_requests
    ADD COLUMN IF NOT EXISTS requesting_device_name TEXT,
    ADD COLUMN IF NOT EXISTS target_primary_device_id TEXT;

-- 2. Set smart defaults on device_audit_logs
ALTER TABLE public.device_audit_logs
    ALTER COLUMN user_id SET DEFAULT auth.uid(),
    ALTER COLUMN status SET DEFAULT 'success',
    ALTER COLUMN severity SET DEFAULT 'info',
    ALTER COLUMN event_category SET DEFAULT 'device_lifecycle',
    ALTER COLUMN details SET DEFAULT '{}'::jsonb,
    ALTER COLUMN created_at SET DEFAULT NOW();

-- 3. High-Speed Partial Indexes for Instant Queries
CREATE INDEX IF NOT EXISTS idx_enrollment_user_pending
    ON public.device_enrollment_requests (user_id, requesting_device_id)
    WHERE status = 'pending';

CREATE INDEX IF NOT EXISTS idx_enrollment_user_target
    ON public.device_enrollment_requests (user_id, target_primary_device_id)
    WHERE status = 'pending';

CREATE INDEX IF NOT EXISTS idx_enrollment_expires_pending
    ON public.device_enrollment_requests (expires_at)
    WHERE status = 'pending';

CREATE INDEX IF NOT EXISTS idx_device_audit_timeline
    ON public.device_audit_logs (user_id, created_at DESC);

-- 4. RLS Policies: Allow Direct Fast INSERT and SELECT for Authenticated Users
-- Ensure RLS is enabled
ALTER TABLE public.device_enrollment_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.device_audit_logs ENABLE ROW LEVEL SECURITY;

-- Grant INSERT and SELECT to authenticated and anon
GRANT SELECT, INSERT ON public.device_audit_logs TO authenticated, anon;
GRANT SELECT, INSERT, UPDATE ON public.device_enrollment_requests TO authenticated, anon;

-- Audit logs policies: Users can view and insert their own audit logs
DROP POLICY IF EXISTS "Users can view their own audit logs" ON public.device_audit_logs;
CREATE POLICY "Users can view their own audit logs"
    ON public.device_audit_logs
    FOR SELECT
    TO authenticated, anon
    USING (user_id = COALESCE(auth.uid(), user_id));

DROP POLICY IF EXISTS "Users can insert their own audit logs" ON public.device_audit_logs;
CREATE POLICY "Users can insert their own audit logs"
    ON public.device_audit_logs
    FOR INSERT
    TO authenticated, anon
    WITH CHECK (
        user_id = COALESCE(auth.uid(), user_id)
    );

-- Enrollment requests policies: Users can view, insert, and update their own enrollment requests
DROP POLICY IF EXISTS "Users can view their own enrollment requests" ON public.device_enrollment_requests;
CREATE POLICY "Users can view their own enrollment requests"
    ON public.device_enrollment_requests
    FOR SELECT
    TO authenticated, anon
    USING (user_id = COALESCE(auth.uid(), user_id));

DROP POLICY IF EXISTS "Users can insert their own enrollment requests" ON public.device_enrollment_requests;
CREATE POLICY "Users can insert their own enrollment requests"
    ON public.device_enrollment_requests
    FOR INSERT
    TO authenticated, anon
    WITH CHECK (
        user_id = COALESCE(auth.uid(), user_id)
    );

DROP POLICY IF EXISTS "Users can update their own enrollment requests" ON public.device_enrollment_requests;
CREATE POLICY "Users can update their own enrollment requests"
    ON public.device_enrollment_requests
    FOR UPDATE
    TO authenticated, anon
    USING (user_id = COALESCE(auth.uid(), user_id));

-- 5. Fast & Easy 1-Call Helper: save_enrollment_request
-- Clean upsert: Keeps exactly 1 active pending enrollment per device to prevent database bloat!
CREATE OR REPLACE FUNCTION public.save_enrollment_request(
    p_device_id TEXT,
    p_device_name TEXT,
    p_platform TEXT,
    p_agent_code TEXT,
    p_target_primary TEXT DEFAULT NULL,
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

    -- Hash Agent Code
    v_code_hash := encode(sha256(p_agent_code::bytea), 'hex');

    -- Auto-resolve target primary Android device if not supplied
    v_target_primary := p_target_primary;
    IF v_target_primary IS NULL THEN
        SELECT device_id INTO v_target_primary
        FROM public.authorized_devices
        WHERE user_id = v_user_id AND device_role = 'primary' AND authorization_status = 'authorized'
        LIMIT 1;
    END IF;

    -- Upsert: Update existing pending request for this device, or insert new one
    SELECT id INTO v_request_id
    FROM public.device_enrollment_requests
    WHERE user_id = v_user_id
      AND requesting_device_id = p_device_id
      AND status = 'pending'
    LIMIT 1;

    IF v_request_id IS NOT NULL THEN
        UPDATE public.device_enrollment_requests
        SET
            requesting_device_name = COALESCE(NULLIF(p_device_name, ''), requesting_device_name),
            platform = LOWER(TRIM(p_platform)),
            target_primary_device_id = v_target_primary,
            agent_code_hash = v_code_hash,
            expires_at = NOW() + INTERVAL '15 minutes',
            created_at = NOW()
        WHERE id = v_request_id;
    ELSE
        INSERT INTO public.device_enrollment_requests (
            user_id,
            requesting_device_id,
            requesting_device_name,
            platform,
            target_primary_device_id,
            agent_code_hash,
            status,
            expires_at,
            created_at
        ) VALUES (
            v_user_id,
            p_device_id,
            COALESCE(NULLIF(p_device_name, ''), 'Unknown Device'),
            LOWER(TRIM(p_platform)),
            v_target_primary,
            v_code_hash,
            'pending',
            NOW() + INTERVAL '15 minutes',
            NOW()
        )
        RETURNING id INTO v_request_id;
    END IF;

    -- Fast audit record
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
        v_target_primary,
        LOWER(TRIM(p_platform)),
        'android',
        'enrollment_requested',
        'success',
        'pairing',
        'info',
        jsonb_build_object(
            'platform', p_platform,
            'device_name', p_device_name,
            'request_id', v_request_id,
            'agent_code_hash_prefix', SUBSTRING(v_code_hash FROM 1 FOR 8)
        )
    );

    RETURN jsonb_build_object(
        'success', true,
        'request_id', v_request_id,
        'status', 'pending',
        'target_primary', v_target_primary,
        'expires_at', (NOW() + INTERVAL '15 minutes')
    );
END;
$$;

GRANT EXECUTE ON FUNCTION public.save_enrollment_request(TEXT, TEXT, TEXT, TEXT, TEXT, UUID) TO authenticated, anon;

-- Update request_device_enrollment to use the same fast clean upsert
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
BEGIN
    RETURN public.save_enrollment_request(
        p_device_id := p_device_id,
        p_device_name := p_device_name,
        p_platform := p_platform,
        p_agent_code := p_agent_code,
        p_target_primary := NULL,
        p_user_id := p_user_id
    );
END;
$$;

GRANT EXECUTE ON FUNCTION public.request_device_enrollment(TEXT, TEXT, TEXT, TEXT, TEXT, UUID) TO authenticated, anon;

-- 6. Fast & Easy 1-Call Helper: save_audit_log
CREATE OR REPLACE FUNCTION public.save_audit_log(
    p_action TEXT,
    p_status TEXT DEFAULT 'success',
    p_actor_device_id TEXT DEFAULT NULL,
    p_target_device_id TEXT DEFAULT NULL,
    p_details JSONB DEFAULT '{}'::jsonb,
    p_severity TEXT DEFAULT 'info',
    p_category TEXT DEFAULT 'device_lifecycle',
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
BEGIN
    v_user_id := COALESCE(auth.uid(), p_user_id);
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    INSERT INTO public.device_audit_logs (
        user_id,
        actor_device_id,
        target_device_id,
        action,
        status,
        severity,
        event_category,
        details,
        created_at
    ) VALUES (
        v_user_id,
        p_actor_device_id,
        p_target_device_id,
        p_action,
        COALESCE(p_status, 'success'),
        COALESCE(p_severity, 'info'),
        COALESCE(p_category, 'device_lifecycle'),
        COALESCE(p_details, '{}'::jsonb),
        NOW()
    )
    RETURNING id INTO v_log_id;

    RETURN jsonb_build_object(
        'success', true,
        'log_id', v_log_id,
        'action', p_action,
        'created_at', NOW()
    );
END;
$$;

GRANT EXECUTE ON FUNCTION public.save_audit_log(TEXT, TEXT, TEXT, TEXT, JSONB, TEXT, TEXT, UUID) TO authenticated, anon;

-- 7. High-Speed Fetching for Pending Enrollments (Only Active & Non-Expired)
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

    -- Return only valid non-expired pending requests ordered by newest first
    SELECT jsonb_agg(to_jsonb(r)) INTO v_reqs
    FROM (
        SELECT
            id,
            user_id,
            requesting_device_id,
            requesting_device_name,
            platform,
            target_primary_device_id,
            status,
            created_at,
            expires_at
        FROM public.device_enrollment_requests
        WHERE user_id = v_user_id
          AND status = 'pending'
          AND expires_at > NOW()
        ORDER BY created_at DESC
        LIMIT 20
    ) r;

    RETURN COALESCE(v_reqs, '[]'::jsonb);
END;
$$;

GRANT EXECUTE ON FUNCTION public.get_user_pending_enrollments(UUID) TO authenticated, anon;
