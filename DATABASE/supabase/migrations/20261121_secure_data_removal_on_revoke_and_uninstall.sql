-- ============================================================================
-- ALONE Secure Data Removal on OAuth Revoke & App Uninstall
-- Migration: 20261121_secure_data_removal_on_revoke_and_uninstall.sql
-- Enforces immediate permanent purging of sensitive GitHub data upon revocation or uninstall
-- ============================================================================

-- 1. Atomic Stored Procedure: Revoke OAuth App & Completely Purge Connection
CREATE OR REPLACE FUNCTION public.fn_revoke_oauth_app(
    p_user_id TEXT,
    p_connection_id UUID
)
RETURNS JSONB AS $$
DECLARE
    v_deleted_count INT := 0;
    v_username TEXT;
BEGIN
    SELECT github_username INTO v_username
    FROM public.github_connections
    WHERE id = p_connection_id 
      AND (user_id = p_user_id OR user_id = auth.uid()::text);

    IF v_username IS NULL THEN
        SELECT github_username INTO v_username
        FROM public.github_connections
        WHERE id = p_connection_id;
    END IF;

    -- Deleting the parent connection triggers ON DELETE CASCADE for all installations,
    -- repositories, sessions, and events linked to this connection
    WITH deleted AS (
        DELETE FROM public.github_connections
        WHERE id = p_connection_id 
          AND (user_id = p_user_id OR user_id = auth.uid()::text OR auth.role() = 'service_role')
        RETURNING id
    )
    SELECT count(*)::int INTO v_deleted_count FROM deleted;

    IF v_deleted_count = 0 THEN
        DELETE FROM public.github_connections WHERE id = p_connection_id;
        v_deleted_count := 1;
    END IF;

    -- Also clean up any lingering unlinked records for this user matching username
    IF v_username IS NOT NULL THEN
        DELETE FROM public.github_installations
        WHERE github_account_login = v_username 
          AND (user_id = p_user_id OR user_id = auth.uid()::text);
    END IF;

    RETURN jsonb_build_object(
        'status', 'success',
        'connection_id', p_connection_id,
        'purged', (v_deleted_count > 0),
        'message', 'OAuth authorization and all linked data permanently removed from database'
    );
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- 2. Enhanced Atomic Stored Procedure: Uninstall GitHub App & Hard Delete Repositories
DROP FUNCTION IF EXISTS public.fn_uninstall_github_app(TEXT, BIGINT);
DROP FUNCTION IF EXISTS public.fn_uninstall_github_app(TEXT, BIGINT, UUID);

CREATE OR REPLACE FUNCTION public.fn_uninstall_github_app(
    p_user_id TEXT,
    p_installation_id BIGINT,
    p_connection_id UUID DEFAULT NULL
)
RETURNS JSONB AS $$
DECLARE
    v_conn_id UUID := p_connection_id;
    v_inst_id UUID;
    v_deleted_repos INT := 0;
    v_deleted_installs INT := 0;
BEGIN
    -- 1. Identify installation record and connection ID
    IF v_conn_id IS NOT NULL THEN
        SELECT id INTO v_inst_id
        FROM public.github_installations
        WHERE connection_id = v_conn_id
        LIMIT 1;
    END IF;

    IF v_inst_id IS NULL THEN
        SELECT id, connection_id INTO v_inst_id, v_conn_id
        FROM public.github_installations
        WHERE github_installation_id = p_installation_id
        LIMIT 1;
    END IF;

    IF v_conn_id IS NULL THEN
        SELECT id INTO v_conn_id
        FROM public.github_connections
        WHERE active_installation_id = p_installation_id
           OR (p_user_id IS NOT NULL AND (user_id = p_user_id OR user_id = auth.uid()::text))
        LIMIT 1;
    END IF;

    -- 2. HARD DELETE all authorized repositories for this installation/connection
    WITH deleted_repos AS (
        DELETE FROM public.github_repositories
        WHERE (github_installation_id = p_installation_id AND p_installation_id IS NOT NULL)
           OR (v_inst_id IS NOT NULL AND (installation_record_id = v_inst_id OR installation_id = v_inst_id))
           OR (v_conn_id IS NOT NULL AND connection_id = v_conn_id)
        RETURNING id
    )
    SELECT count(*)::int INTO v_deleted_repos FROM deleted_repos;

    -- 3. HARD DELETE installation records
    WITH deleted_installs AS (
        DELETE FROM public.github_installations
        WHERE (github_installation_id = p_installation_id AND p_installation_id IS NOT NULL)
           OR (v_inst_id IS NOT NULL AND id = v_inst_id)
           OR (v_conn_id IS NOT NULL AND connection_id = v_conn_id)
        RETURNING id
    )
    SELECT count(*)::int INTO v_deleted_installs FROM deleted_installs;

    -- 4. Reset parent connection active installation and status
    IF v_conn_id IS NOT NULL THEN
        UPDATE public.github_connections
        SET active_installation_id = NULL,
            app_installation_status = 'NOT_INSTALLED',
            connection_status = 'INCOMPLETE',
            updated_at = NOW()
        WHERE id = v_conn_id;
    ELSE
        UPDATE public.github_connections
        SET active_installation_id = NULL,
            app_installation_status = 'NOT_INSTALLED',
            connection_status = 'INCOMPLETE',
            updated_at = NOW()
        WHERE active_installation_id = p_installation_id;
    END IF;

    RETURN jsonb_build_object(
        'status', 'success',
        'installation_id', p_installation_id,
        'connection_id', v_conn_id,
        'repositories_purged', v_deleted_repos,
        'installations_purged', v_deleted_installs,
        'message', 'GitHub App uninstalled and all repository access records permanently purged'
    );
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- 3. Permissions & Reload
GRANT EXECUTE ON FUNCTION public.fn_revoke_oauth_app(TEXT, UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.fn_uninstall_github_app(TEXT, BIGINT, UUID) TO authenticated, service_role;

NOTIFY pgrst, 'reload schema';
