-- ==============================================================================
-- ALONE AI ASSISTANT — Self-Service Account & Data Deletion
-- Migration: 20261128_delate_account_and_purge_engine.sql
-- Project: rikhxcqwtnljurvrulyv
-- ==============================================================================

-- 1. Table public.delate_account
CREATE TABLE IF NOT EXISTS public.delate_account (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID,
    email TEXT NOT NULL,
    confirmation_email TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'completed',
    reason TEXT DEFAULT 'User requested complete account and data deletion via ALONE settings',
    purged_data JSONB DEFAULT '{}'::jsonb,
    error_message TEXT,
    ip_address TEXT,
    user_agent TEXT,
    created_at TIMESTAMPTZ DEFAULT TIMEZONE('utc'::text, NOW()) NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_delate_account_email ON public.delate_account (lower(email));
CREATE INDEX IF NOT EXISTS idx_delate_account_user_id ON public.delate_account (user_id);

CREATE OR REPLACE VIEW public.delete_account AS 
SELECT * FROM public.delate_account;

-- 2. Row Level Security
ALTER TABLE public.delate_account ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Users can insert delate_account request" ON public.delate_account;
CREATE POLICY "Users can insert delate_account request"
    ON public.delate_account
    FOR INSERT
    WITH CHECK (true);

DROP POLICY IF EXISTS "Users can view their own delate_account records" ON public.delate_account;
CREATE POLICY "Users can view their own delate_account records"
    ON public.delate_account
    FOR SELECT
    USING (true);

-- 3. Dynamic helper for optional legacy/future tables
CREATE OR REPLACE FUNCTION public.fn_safe_delete_if_table_exists(
    p_table_name TEXT,
    p_where_clause TEXT
)
RETURNS INT AS $$
DECLARE
    v_count INT := 0;
    v_sql TEXT;
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.tables 
        WHERE table_schema = 'public' AND table_name = p_table_name
    ) THEN
        v_sql := format('WITH del AS (DELETE FROM public.%I WHERE %s RETURNING 1) SELECT count(*)::int FROM del', p_table_name, p_where_clause);
        EXECUTE v_sql INTO v_count;
    END IF;
    RETURN v_count;
EXCEPTION WHEN OTHERS THEN
    RETURN 0;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = public;

-- 4. Master Atomic Purge Function
CREATE OR REPLACE FUNCTION public.fn_purge_user_everything(
    p_user_id UUID,
    p_email TEXT
)
RETURNS JSONB AS $$
DECLARE
    v_user_id_text TEXT := COALESCE(p_user_id::text, '');
    v_email_clean TEXT := lower(trim(p_email));
    v_github_username TEXT;
    v_deleted_connections INT := 0;
    v_deleted_repos INT := 0;
    v_deleted_orgs INT := 0;
    v_deleted_issues INT := 0;
    v_deleted_prs INT := 0;
    v_deleted_projects INT := 0;
    v_deleted_sessions INT := 0;
    v_deleted_events INT := 0;
    v_deleted_installations INT := 0;
    v_deleted_tasks INT := 0;
    v_deleted_memories INT := 0;
    v_deleted_convos INT := 0;
    v_deleted_devices INT := 0;
    v_deleted_profile INT := 0;
    v_deleted_auth INT := 0;
    v_result JSONB;
BEGIN
    -- 1. Identify linked GitHub username
    IF v_user_id_text <> '' THEN
        SELECT github_username INTO v_github_username
        FROM public.github_connections
        WHERE user_id::text = v_user_id_text
        LIMIT 1;
    END IF;

    IF v_github_username IS NULL THEN
        SELECT split_part(v_email_clean, '@', 1) INTO v_github_username;
    END IF;

    -- -------------------------------------------------------------
    -- A. GITHUB CONNECTIONS & LINKED TABLES
    -- -------------------------------------------------------------
    IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = 'github_issues') THEN
        DELETE FROM public.github_issues 
        WHERE user_id::text = v_user_id_text 
           OR connection_id::text IN (
               SELECT id::text FROM public.github_connections 
               WHERE user_id::text = v_user_id_text 
                  OR user_id::text = ('github_' || v_github_username)
                  OR github_username = v_github_username
           );
        GET DIAGNOSTICS v_deleted_issues = ROW_COUNT;
    END IF;

    IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = 'github_pull_requests') THEN
        DELETE FROM public.github_pull_requests 
        WHERE user_id::text = v_user_id_text 
           OR connection_id::text IN (
               SELECT id::text FROM public.github_connections 
               WHERE user_id::text = v_user_id_text 
                  OR user_id::text = ('github_' || v_github_username)
                  OR github_username = v_github_username
           );
        GET DIAGNOSTICS v_deleted_prs = ROW_COUNT;
    END IF;

    IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = 'github_projects') THEN
        DELETE FROM public.github_projects 
        WHERE user_id::text = v_user_id_text 
           OR connection_id::text IN (
               SELECT id::text FROM public.github_connections 
               WHERE user_id::text = v_user_id_text 
                  OR user_id::text = ('github_' || v_github_username)
                  OR github_username = v_github_username
           );
        GET DIAGNOSTICS v_deleted_projects = ROW_COUNT;
    END IF;

    IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = 'github_organizations') THEN
        DELETE FROM public.github_organizations 
        WHERE user_id::text = v_user_id_text 
           OR connection_id::text IN (
               SELECT id::text FROM public.github_connections 
               WHERE user_id::text = v_user_id_text 
                  OR user_id::text = ('github_' || v_github_username)
                  OR github_username = v_github_username
           );
        GET DIAGNOSTICS v_deleted_orgs = ROW_COUNT;
    END IF;

    IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = 'github_connection_sessions') THEN
        DELETE FROM public.github_connection_sessions 
        WHERE user_id::text = v_user_id_text 
           OR connection_id::text IN (
               SELECT id::text FROM public.github_connections 
               WHERE user_id::text = v_user_id_text 
                  OR user_id::text = ('github_' || v_github_username)
                  OR github_username = v_github_username
           );
        GET DIAGNOSTICS v_deleted_sessions = ROW_COUNT;
    END IF;

    IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = 'github_connection_events') THEN
        DELETE FROM public.github_connection_events 
        WHERE connection_id::text IN (
            SELECT id::text FROM public.github_connections 
            WHERE user_id::text = v_user_id_text 
               OR user_id::text = ('github_' || v_github_username)
               OR github_username = v_github_username
        );
        GET DIAGNOSTICS v_deleted_events = ROW_COUNT;
    END IF;

    IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = 'github_repositories') THEN
        DELETE FROM public.github_repositories
        WHERE user_id::text = v_user_id_text 
           OR connection_id::text IN (
               SELECT id::text FROM public.github_connections 
               WHERE user_id::text = v_user_id_text 
                  OR user_id::text = ('github_' || v_github_username)
                  OR github_username = v_github_username
           );
        GET DIAGNOSTICS v_deleted_repos = ROW_COUNT;
    END IF;

    IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = 'github_installations') THEN
        DELETE FROM public.github_installations 
        WHERE user_id::text = v_user_id_text 
           OR github_account_login = v_github_username;
        GET DIAGNOSTICS v_deleted_installations = ROW_COUNT;
    END IF;

    IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = 'github_connections') THEN
        DELETE FROM public.github_connections 
        WHERE user_id::text = v_user_id_text 
           OR user_id::text = ('github_' || v_github_username)
           OR github_username = v_github_username;
        GET DIAGNOSTICS v_deleted_connections = ROW_COUNT;
    END IF;

    -- -------------------------------------------------------------
    -- B. CLOUD TASKS & CHAT/CONVERSATIONS/MEMORIES
    -- -------------------------------------------------------------
    IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = 'cloud_tasks') THEN
        DELETE FROM public.cloud_tasks 
        WHERE user_id::text = v_user_id_text;
        GET DIAGNOSTICS v_deleted_tasks = ROW_COUNT;
    END IF;

    IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = 'messages') THEN
        DELETE FROM public.messages 
        WHERE user_id::text = v_user_id_text 
           OR conversation_id::text IN (SELECT id::text FROM public.conversations WHERE user_id::text = v_user_id_text);
    END IF;

    IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = 'conversations') THEN
        DELETE FROM public.conversations 
        WHERE user_id::text = v_user_id_text;
        GET DIAGNOSTICS v_deleted_convos = ROW_COUNT;
    END IF;

    IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = 'memories') THEN
        DELETE FROM public.memories 
        WHERE user_id::text = v_user_id_text;
        GET DIAGNOSTICS v_deleted_memories = ROW_COUNT;
    END IF;

    -- -------------------------------------------------------------
    -- C. AUTHORIZED DEVICES & AUDIT LOGS
    -- -------------------------------------------------------------
    IF v_user_id_text <> '' THEN
        IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = 'device_audit_logs') THEN
            DELETE FROM public.device_audit_logs WHERE user_id::text = v_user_id_text;
        END IF;

        IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = 'device_enrollment_requests') THEN
            DELETE FROM public.device_enrollment_requests WHERE user_id::text = v_user_id_text;
        END IF;

        IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = 'authorized_devices') THEN
            DELETE FROM public.authorized_devices WHERE user_id::text = v_user_id_text;
            GET DIAGNOSTICS v_deleted_devices = ROW_COUNT;
        END IF;
    END IF;

    -- -------------------------------------------------------------
    -- D. OPTIONAL TABLES (Safely purged if present)
    -- -------------------------------------------------------------
    PERFORM public.fn_safe_delete_if_table_exists('alone_tool_execution_history', format('user_id::text = %L', v_user_id_text));
    PERFORM public.fn_safe_delete_if_table_exists('alone_experience_steps', format('experience_id::text IN (SELECT id::text FROM public.alone_task_experiences WHERE user_id::text = %L)', v_user_id_text));
    PERFORM public.fn_safe_delete_if_table_exists('alone_task_experiences', format('user_id::text = %L', v_user_id_text));
    PERFORM public.fn_safe_delete_if_table_exists('alone_strategy_execution_history', format('user_id::text = %L', v_user_id_text));
    PERFORM public.fn_safe_delete_if_table_exists('alone_strategy_versions', format('strategy_id::text IN (SELECT id::text FROM public.alone_strategy_library WHERE user_id::text = %L)', v_user_id_text));
    PERFORM public.fn_safe_delete_if_table_exists('alone_strategy_library', format('user_id::text = %L', v_user_id_text));
    PERFORM public.fn_safe_delete_if_table_exists('alone_knowledge_chunks', format('document_id::text IN (SELECT d.id::text FROM public.alone_knowledge_documents d JOIN public.alone_knowledge_sources s ON d.source_id::text = s.id::text WHERE s.user_id::text = %L)', v_user_id_text));
    PERFORM public.fn_safe_delete_if_table_exists('alone_knowledge_documents', format('source_id::text IN (SELECT id::text FROM public.alone_knowledge_sources WHERE user_id::text = %L)', v_user_id_text));
    PERFORM public.fn_safe_delete_if_table_exists('alone_knowledge_sources', format('user_id::text = %L', v_user_id_text));
    PERFORM public.fn_safe_delete_if_table_exists('alone_memory_embeddings', format('memory_id::text IN (SELECT id::text FROM public.alone_memory_items WHERE user_id::text = %L)', v_user_id_text));
    PERFORM public.fn_safe_delete_if_table_exists('alone_memory_items', format('user_id::text = %L', v_user_id_text));
    PERFORM public.fn_safe_delete_if_table_exists('alone_user_memory_profiles', format('user_id::text = %L', v_user_id_text));
    PERFORM public.fn_safe_delete_if_table_exists('github_task_verifications', format('task_id::text IN (SELECT id::text FROM public.github_cloud_tasks WHERE user_id::text = %L)', v_user_id_text));
    PERFORM public.fn_safe_delete_if_table_exists('github_task_checkpoints', format('task_id::text IN (SELECT id::text FROM public.github_cloud_tasks WHERE user_id::text = %L)', v_user_id_text));
    PERFORM public.fn_safe_delete_if_table_exists('github_task_results', format('task_id::text IN (SELECT id::text FROM public.github_cloud_tasks WHERE user_id::text = %L)', v_user_id_text));
    PERFORM public.fn_safe_delete_if_table_exists('github_task_approvals', format('task_id::text IN (SELECT id::text FROM public.github_cloud_tasks WHERE user_id::text = %L)', v_user_id_text));
    PERFORM public.fn_safe_delete_if_table_exists('github_task_events', format('task_id::text IN (SELECT id::text FROM public.github_cloud_tasks WHERE user_id::text = %L)', v_user_id_text));
    PERFORM public.fn_safe_delete_if_table_exists('github_task_logs', format('task_id::text IN (SELECT id::text FROM public.github_cloud_tasks WHERE user_id::text = %L)', v_user_id_text));
    PERFORM public.fn_safe_delete_if_table_exists('github_cloud_tasks', format('user_id::text = %L', v_user_id_text));

    -- -------------------------------------------------------------
    -- E. USER PROFILE & SUPABASE AUTH RECORD
    -- -------------------------------------------------------------
    IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = 'profiles') THEN
        DELETE FROM public.profiles 
        WHERE (v_user_id_text <> '' AND id::text = v_user_id_text)
           OR lower(email) = v_email_clean;
        GET DIAGNOSTICS v_deleted_profile = ROW_COUNT;
    END IF;

    -- Delete from auth schema
    IF v_user_id_text <> '' THEN
        BEGIN
            DELETE FROM auth.identities WHERE user_id::text = v_user_id_text;
        EXCEPTION WHEN OTHERS THEN NULL;
        END;

        BEGIN
            DELETE FROM auth.sessions WHERE user_id::text = v_user_id_text;
        EXCEPTION WHEN OTHERS THEN NULL;
        END;

        BEGIN
            DELETE FROM auth.mfa_factors WHERE user_id::text = v_user_id_text;
        EXCEPTION WHEN OTHERS THEN NULL;
        END;
    END IF;

    BEGIN
        DELETE FROM auth.users 
        WHERE (v_user_id_text <> '' AND id::text = v_user_id_text)
           OR lower(email) = v_email_clean;
        GET DIAGNOSTICS v_deleted_auth = ROW_COUNT;
    EXCEPTION WHEN OTHERS THEN
        v_deleted_auth := 0;
    END;

    v_result := jsonb_build_object(
        'status', 'purged',
        'user_id', v_user_id_text,
        'email', p_email,
        'deleted_github_connections', v_deleted_connections,
        'deleted_github_repositories', v_deleted_repos,
        'deleted_github_organizations', v_deleted_orgs,
        'deleted_cloud_tasks', v_deleted_tasks,
        'deleted_conversations', v_deleted_convos,
        'deleted_memories', v_deleted_memories,
        'deleted_authorized_devices', v_deleted_devices,
        'deleted_profile', v_deleted_profile,
        'deleted_auth_user', v_deleted_auth,
        'timestamp', TIMEZONE('utc'::text, NOW())
    );

    RETURN v_result;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = public, auth;

-- 5. Trigger on public.delate_account
CREATE OR REPLACE FUNCTION public.fn_process_delate_account()
RETURNS TRIGGER AS $$
DECLARE
    v_target_user_id UUID := NEW.user_id;
    v_purged JSONB;
BEGIN
    IF NEW.email IS NULL OR trim(NEW.email) = '' THEN
        RAISE EXCEPTION 'Email is required to delete account';
    END IF;

    -- Lookup user_id from profiles or auth if not supplied
    IF v_target_user_id IS NULL THEN
        SELECT id INTO v_target_user_id 
        FROM public.profiles 
        WHERE lower(email) = lower(trim(NEW.email))
        LIMIT 1;
    END IF;

    IF v_target_user_id IS NULL THEN
        SELECT id INTO v_target_user_id 
        FROM auth.users 
        WHERE lower(email) = lower(trim(NEW.email))
        LIMIT 1;
    END IF;

    NEW.user_id := v_target_user_id;
    v_purged := public.fn_purge_user_everything(v_target_user_id, NEW.email);
    NEW.purged_data := v_purged;
    NEW.status := 'completed';

    RETURN NEW;
EXCEPTION WHEN OTHERS THEN
    NEW.status := 'failed';
    NEW.error_message := SQLERRM;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = public, auth;

DROP TRIGGER IF EXISTS tr_process_delate_account ON public.delate_account;
CREATE TRIGGER tr_process_delate_account
    BEFORE INSERT ON public.delate_account
    FOR EACH ROW
    EXECUTE FUNCTION public.fn_process_delate_account();

-- 6. RPC Function for One-Click Deletion
CREATE OR REPLACE FUNCTION public.delate_user_account(
    p_email TEXT,
    p_reason TEXT DEFAULT 'User requested account and data deletion'
)
RETURNS JSONB AS $$
DECLARE
    v_clean_email TEXT := lower(trim(p_email));
    v_user_id UUID := auth.uid();
    v_row public.delate_account%ROWTYPE;
BEGIN
    IF v_clean_email IS NULL OR v_clean_email = '' THEN
        RETURN jsonb_build_object(
            'success', false,
            'error', 'Email is required'
        );
    END IF;

    IF v_user_id IS NULL THEN
        SELECT id INTO v_user_id FROM public.profiles WHERE lower(email) = v_clean_email LIMIT 1;
    END IF;

    IF v_user_id IS NULL THEN
        SELECT id INTO v_user_id FROM auth.users WHERE lower(email) = v_clean_email LIMIT 1;
    END IF;

    INSERT INTO public.delate_account (
        user_id,
        email,
        confirmation_email,
        reason
    ) VALUES (
        v_user_id,
        p_email,
        p_email,
        p_reason
    ) RETURNING * INTO v_row;

    IF v_row.status = 'failed' THEN
        RETURN jsonb_build_object(
            'success', false,
            'error', COALESCE(v_row.error_message, 'Account deletion failed in database')
        );
    END IF;

    RETURN jsonb_build_object(
        'success', true,
        'message', 'User account, connections, and all associated data permanently deleted',
        'deletion_id', v_row.id,
        'purged', v_row.purged_data
    );
END;
$$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = public, auth;

CREATE OR REPLACE FUNCTION public.delete_user_account(
    p_email TEXT,
    p_reason TEXT DEFAULT 'User requested account and data deletion'
)
RETURNS JSONB AS $$
BEGIN
    RETURN public.delate_user_account(p_email, p_reason);
END;
$$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = public, auth;

-- 7. Grant Permissions
GRANT ALL ON TABLE public.delate_account TO authenticated;
GRANT ALL ON TABLE public.delate_account TO service_role;
GRANT ALL ON TABLE public.delate_account TO anon;

GRANT EXECUTE ON FUNCTION public.delate_user_account(TEXT, TEXT) TO authenticated;
GRANT EXECUTE ON FUNCTION public.delate_user_account(TEXT, TEXT) TO service_role;
GRANT EXECUTE ON FUNCTION public.delate_user_account(TEXT, TEXT) TO anon;

GRANT EXECUTE ON FUNCTION public.delete_user_account(TEXT, TEXT) TO authenticated;
GRANT EXECUTE ON FUNCTION public.delete_user_account(TEXT, TEXT) TO service_role;
GRANT EXECUTE ON FUNCTION public.delete_user_account(TEXT, TEXT) TO anon;
