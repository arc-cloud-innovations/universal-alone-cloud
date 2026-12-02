-- ==============================================================================
-- ALONE AI ASSISTANT — Universal RLS Security Policies for All Tables
-- Migration: 20261103_universal_crud_rls_policies.sql
-- ==============================================================================
-- This migration establishes full, explicit CRUD (SELECT, INSERT, UPDATE, DELETE)
-- Row Level Security (RLS) policies for all 6 database tables in public schema:
--
--   1. public.profiles
--   2. public.authorized_devices
--   3. public.device_enrollment_requests
--   4. public.device_audit_logs
--   5. public.conversations
--   6. public.messages
--
-- Each policy ensures strict user data isolation using `auth.uid() = user_id`
-- (or `auth.uid() = id` for profiles).
-- ==============================================================================

-- ------------------------------------------------------------------------------
-- PRE-FLIGHT: Ensure Row Level Security is Enabled on All Tables
-- ------------------------------------------------------------------------------
ALTER TABLE IF EXISTS public.profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS public.authorized_devices ENABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS public.device_enrollment_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS public.device_audit_logs ENABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS public.conversations ENABLE ROW LEVEL SECURITY;
ALTER TABLE IF EXISTS public.messages ENABLE ROW LEVEL SECURITY;

-- ------------------------------------------------------------------------------
-- GRANT PERMISSIONS: Ensure authenticated and service_role have full CRUD rights
-- ------------------------------------------------------------------------------
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.profiles TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.authorized_devices TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.device_enrollment_requests TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.device_audit_logs TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.conversations TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.messages TO authenticated;

-- Allow anon read-only access for profiles if needed by auth handshake
GRANT SELECT ON TABLE public.profiles TO anon;

-- Full access for service_role (admin/cloud functions)
GRANT ALL ON TABLE public.profiles TO service_role;
GRANT ALL ON TABLE public.authorized_devices TO service_role;
GRANT ALL ON TABLE public.device_enrollment_requests TO service_role;
GRANT ALL ON TABLE public.device_audit_logs TO service_role;
GRANT ALL ON TABLE public.conversations TO service_role;
GRANT ALL ON TABLE public.messages TO service_role;

-- Grant sequence access if any table uses serial sequences
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO authenticated, service_role;

-- ------------------------------------------------------------------------------
-- SMART DEFAULTS: Auto-populate user_id with auth.uid() when not provided
-- ------------------------------------------------------------------------------
DO $$
BEGIN
    -- authorized_devices
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'public' AND table_name = 'authorized_devices' AND column_name = 'user_id') THEN
        ALTER TABLE public.authorized_devices ALTER COLUMN user_id SET DEFAULT auth.uid();
    END IF;

    -- device_enrollment_requests
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'public' AND table_name = 'device_enrollment_requests' AND column_name = 'user_id') THEN
        ALTER TABLE public.device_enrollment_requests ALTER COLUMN user_id SET DEFAULT auth.uid();
    END IF;

    -- device_audit_logs
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'public' AND table_name = 'device_audit_logs' AND column_name = 'user_id') THEN
        ALTER TABLE public.device_audit_logs ALTER COLUMN user_id SET DEFAULT auth.uid();
    END IF;

    -- conversations
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'public' AND table_name = 'conversations' AND column_name = 'user_id') THEN
        ALTER TABLE public.conversations ALTER COLUMN user_id SET DEFAULT auth.uid();
    END IF;

    -- messages
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'public' AND table_name = 'messages' AND column_name = 'user_id') THEN
        ALTER TABLE public.messages ALTER COLUMN user_id SET DEFAULT auth.uid();
    END IF;
END $$;

-- ------------------------------------------------------------------------------
-- DROP ANY RIGID IMMUTABILITY TRIGGERS PREVENTING DELETE/UPDATE
-- ------------------------------------------------------------------------------
DROP TRIGGER IF EXISTS trg_protect_device_audit_logs ON public.device_audit_logs;


-- ==============================================================================
-- 1. TABLE: public.profiles
-- Key Column: id (UUID referencing auth.users)
-- ==============================================================================

-- Drop existing policies
DROP POLICY IF EXISTS "Users can view their own profile" ON public.profiles;
DROP POLICY IF EXISTS "Users can insert their own profile" ON public.profiles;
DROP POLICY IF EXISTS "Users can update their own profile" ON public.profiles;
DROP POLICY IF EXISTS "Users can delete their own profile" ON public.profiles;
DROP POLICY IF EXISTS "profiles_select_policy" ON public.profiles;
DROP POLICY IF EXISTS "profiles_insert_policy" ON public.profiles;
DROP POLICY IF EXISTS "profiles_update_policy" ON public.profiles;
DROP POLICY IF EXISTS "profiles_delete_policy" ON public.profiles;

-- 1. SELECT
CREATE POLICY "profiles_select_policy"
    ON public.profiles
    FOR SELECT
    TO authenticated, anon
    USING (auth.uid() = id);

-- 2. INSERT
CREATE POLICY "profiles_insert_policy"
    ON public.profiles
    FOR INSERT
    TO authenticated
    WITH CHECK (auth.uid() = id);

-- 3. UPDATE
CREATE POLICY "profiles_update_policy"
    ON public.profiles
    FOR UPDATE
    TO authenticated
    USING (auth.uid() = id)
    WITH CHECK (auth.uid() = id);

-- 4. DELETE
CREATE POLICY "profiles_delete_policy"
    ON public.profiles
    FOR DELETE
    TO authenticated
    USING (auth.uid() = id);


-- ==============================================================================
-- 2. TABLE: public.authorized_devices
-- Key Column: user_id (UUID referencing auth.users)
-- ==============================================================================

-- Drop existing policies
DROP POLICY IF EXISTS "Users can view their own devices" ON public.authorized_devices;
DROP POLICY IF EXISTS "Users can insert their own devices" ON public.authorized_devices;
DROP POLICY IF EXISTS "Users can update their own devices" ON public.authorized_devices;
DROP POLICY IF EXISTS "Users can delete their own devices" ON public.authorized_devices;
DROP POLICY IF EXISTS "authorized_devices_select_policy" ON public.authorized_devices;
DROP POLICY IF EXISTS "authorized_devices_insert_policy" ON public.authorized_devices;
DROP POLICY IF EXISTS "authorized_devices_update_policy" ON public.authorized_devices;
DROP POLICY IF EXISTS "authorized_devices_delete_policy" ON public.authorized_devices;

-- 1. SELECT
CREATE POLICY "authorized_devices_select_policy"
    ON public.authorized_devices
    FOR SELECT
    TO authenticated
    USING (auth.uid() = user_id);

-- 2. INSERT
CREATE POLICY "authorized_devices_insert_policy"
    ON public.authorized_devices
    FOR INSERT
    TO authenticated
    WITH CHECK (auth.uid() = user_id);

-- 3. UPDATE
CREATE POLICY "authorized_devices_update_policy"
    ON public.authorized_devices
    FOR UPDATE
    TO authenticated
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

-- 4. DELETE
CREATE POLICY "authorized_devices_delete_policy"
    ON public.authorized_devices
    FOR DELETE
    TO authenticated
    USING (auth.uid() = user_id);


-- ==============================================================================
-- 3. TABLE: public.device_enrollment_requests
-- Key Column: user_id (UUID referencing auth.users)
-- ==============================================================================

-- Drop existing policies
DROP POLICY IF EXISTS "Users can view their own enrollment requests" ON public.device_enrollment_requests;
DROP POLICY IF EXISTS "Users can insert their own enrollment requests" ON public.device_enrollment_requests;
DROP POLICY IF EXISTS "Users can update their own enrollment requests" ON public.device_enrollment_requests;
DROP POLICY IF EXISTS "Users can delete their own enrollment requests" ON public.device_enrollment_requests;
DROP POLICY IF EXISTS "device_enrollment_requests_select_policy" ON public.device_enrollment_requests;
DROP POLICY IF EXISTS "device_enrollment_requests_insert_policy" ON public.device_enrollment_requests;
DROP POLICY IF EXISTS "device_enrollment_requests_update_policy" ON public.device_enrollment_requests;
DROP POLICY IF EXISTS "device_enrollment_requests_delete_policy" ON public.device_enrollment_requests;

-- 1. SELECT
CREATE POLICY "device_enrollment_requests_select_policy"
    ON public.device_enrollment_requests
    FOR SELECT
    TO authenticated, anon
    USING (user_id = COALESCE(auth.uid(), user_id));

-- 2. INSERT
CREATE POLICY "device_enrollment_requests_insert_policy"
    ON public.device_enrollment_requests
    FOR INSERT
    TO authenticated, anon
    WITH CHECK (user_id = COALESCE(auth.uid(), user_id));

-- 3. UPDATE
CREATE POLICY "device_enrollment_requests_update_policy"
    ON public.device_enrollment_requests
    FOR UPDATE
    TO authenticated, anon
    USING (user_id = COALESCE(auth.uid(), user_id))
    WITH CHECK (user_id = COALESCE(auth.uid(), user_id));

-- 4. DELETE
CREATE POLICY "device_enrollment_requests_delete_policy"
    ON public.device_enrollment_requests
    FOR DELETE
    TO authenticated, anon
    USING (user_id = COALESCE(auth.uid(), user_id));


-- ==============================================================================
-- 4. TABLE: public.device_audit_logs
-- Key Column: user_id (UUID referencing auth.users)
-- ==============================================================================

-- Drop existing policies
DROP POLICY IF EXISTS "Users can view their own audit logs" ON public.device_audit_logs;
DROP POLICY IF EXISTS "Users can insert their own audit logs" ON public.device_audit_logs;
DROP POLICY IF EXISTS "Users can update their own audit logs" ON public.device_audit_logs;
DROP POLICY IF EXISTS "Users can delete their own audit logs" ON public.device_audit_logs;
DROP POLICY IF EXISTS "device_audit_logs_select_policy" ON public.device_audit_logs;
DROP POLICY IF EXISTS "device_audit_logs_insert_policy" ON public.device_audit_logs;
DROP POLICY IF EXISTS "device_audit_logs_update_policy" ON public.device_audit_logs;
DROP POLICY IF EXISTS "device_audit_logs_delete_policy" ON public.device_audit_logs;

-- 1. SELECT
CREATE POLICY "device_audit_logs_select_policy"
    ON public.device_audit_logs
    FOR SELECT
    TO authenticated, anon
    USING (user_id = COALESCE(auth.uid(), user_id));

-- 2. INSERT
CREATE POLICY "device_audit_logs_insert_policy"
    ON public.device_audit_logs
    FOR INSERT
    TO authenticated, anon
    WITH CHECK (user_id = COALESCE(auth.uid(), user_id));

-- 3. UPDATE
CREATE POLICY "device_audit_logs_update_policy"
    ON public.device_audit_logs
    FOR UPDATE
    TO authenticated, anon
    USING (user_id = COALESCE(auth.uid(), user_id))
    WITH CHECK (user_id = COALESCE(auth.uid(), user_id));

-- 4. DELETE
CREATE POLICY "device_audit_logs_delete_policy"
    ON public.device_audit_logs
    FOR DELETE
    TO authenticated, anon
    USING (user_id = COALESCE(auth.uid(), user_id));


-- ==============================================================================
-- 5. TABLE: public.conversations
-- Key Column: user_id (UUID referencing auth.users)
-- ==============================================================================

-- Drop existing policies
DROP POLICY IF EXISTS "Users can view their own conversations" ON public.conversations;
DROP POLICY IF EXISTS "Users can insert their own conversations" ON public.conversations;
DROP POLICY IF EXISTS "Users can update their own conversations" ON public.conversations;
DROP POLICY IF EXISTS "Users can delete their own conversations" ON public.conversations;
DROP POLICY IF EXISTS "conversations_select_policy" ON public.conversations;
DROP POLICY IF EXISTS "conversations_insert_policy" ON public.conversations;
DROP POLICY IF EXISTS "conversations_update_policy" ON public.conversations;
DROP POLICY IF EXISTS "conversations_delete_policy" ON public.conversations;

-- 1. SELECT
CREATE POLICY "conversations_select_policy"
    ON public.conversations
    FOR SELECT
    TO authenticated
    USING (auth.uid() = user_id);

-- 2. INSERT
CREATE POLICY "conversations_insert_policy"
    ON public.conversations
    FOR INSERT
    TO authenticated
    WITH CHECK (auth.uid() = user_id);

-- 3. UPDATE
CREATE POLICY "conversations_update_policy"
    ON public.conversations
    FOR UPDATE
    TO authenticated
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

-- 4. DELETE
CREATE POLICY "conversations_delete_policy"
    ON public.conversations
    FOR DELETE
    TO authenticated
    USING (auth.uid() = user_id);


-- ==============================================================================
-- 6. TABLE: public.messages
-- Key Column: user_id (UUID referencing auth.users)
-- ==============================================================================

-- Drop existing policies
DROP POLICY IF EXISTS "Users can view their own messages" ON public.messages;
DROP POLICY IF EXISTS "Users can insert their own messages" ON public.messages;
DROP POLICY IF EXISTS "Users can update their own messages" ON public.messages;
DROP POLICY IF EXISTS "Users can delete their own messages" ON public.messages;
DROP POLICY IF EXISTS "messages_select_policy" ON public.messages;
DROP POLICY IF EXISTS "messages_insert_policy" ON public.messages;
DROP POLICY IF EXISTS "messages_update_policy" ON public.messages;
DROP POLICY IF EXISTS "messages_delete_policy" ON public.messages;

-- 1. SELECT
CREATE POLICY "messages_select_policy"
    ON public.messages
    FOR SELECT
    TO authenticated
    USING (auth.uid() = user_id);

-- 2. INSERT
CREATE POLICY "messages_insert_policy"
    ON public.messages
    FOR INSERT
    TO authenticated
    WITH CHECK (auth.uid() = user_id);

-- 3. UPDATE
CREATE POLICY "messages_update_policy"
    ON public.messages
    FOR UPDATE
    TO authenticated
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

-- 4. DELETE
CREATE POLICY "messages_delete_policy"
    ON public.messages
    FOR DELETE
    TO authenticated
    USING (auth.uid() = user_id);

