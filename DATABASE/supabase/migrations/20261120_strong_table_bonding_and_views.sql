-- ============================================================================
-- ALONE GitHub Strongly-Bonded Relational Architecture & Unified CRUD
-- Migration: 20261120_strong_table_bonding_and_views.sql
-- Enables strong cascading FKs, lifecycle sync triggers, composite views, and atomic RPCs
-- ============================================================================

-- 1. Standardize and Strengthen Foreign Keys with ON DELETE CASCADE

-- 1A. Repositories: Add direct connection_id referencing github_connections
ALTER TABLE public.github_repositories ADD COLUMN IF NOT EXISTS connection_id UUID;
ALTER TABLE public.github_repositories ADD COLUMN IF NOT EXISTS is_private BOOLEAN;

-- Backfill connection_id from installations
UPDATE public.github_repositories r
SET connection_id = i.connection_id
FROM public.github_installations i
WHERE (r.installation_record_id = i.id OR r.installation_id = i.id OR (r.github_installation_id = i.github_installation_id AND r.github_installation_id IS NOT NULL))
  AND r.connection_id IS NULL
  AND i.connection_id IS NOT NULL;

-- Backfill connection_id from connections if still null
UPDATE public.github_repositories r
SET connection_id = c.id
FROM public.github_connections c
WHERE r.connection_id IS NULL
  AND ((c.active_installation_id = r.github_installation_id AND r.github_installation_id IS NOT NULL) OR (c.user_id = r.user_id AND r.user_id IS NOT NULL));

-- Sync is_private with private column
UPDATE public.github_repositories
SET is_private = private
WHERE is_private IS NULL;

-- Add formal Foreign Key constraint with CASCADE
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'fk_github_repositories_connection_id'
    ) THEN
        ALTER TABLE public.github_repositories 
        ADD CONSTRAINT fk_github_repositories_connection_id 
        FOREIGN KEY (connection_id) REFERENCES public.github_connections(id) ON DELETE CASCADE;
    END IF;
EXCEPTION
    WHEN OTHERS THEN NULL;
END $$;

-- 1B. Connection Sessions: Standardize connection_id
ALTER TABLE public.github_connection_sessions ADD COLUMN IF NOT EXISTS connection_id UUID;

UPDATE public.github_connection_sessions
SET connection_id = github_connection_id
WHERE connection_id IS NULL AND github_connection_id IS NOT NULL;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'fk_github_sessions_connection_id'
    ) THEN
        ALTER TABLE public.github_connection_sessions 
        ADD CONSTRAINT fk_github_sessions_connection_id 
        FOREIGN KEY (connection_id) REFERENCES public.github_connections(id) ON DELETE CASCADE;
    END IF;
EXCEPTION
    WHEN OTHERS THEN NULL;
END $$;

-- 1C. Connection Events: Add installation_record_id
ALTER TABLE public.github_connection_events ADD COLUMN IF NOT EXISTS installation_record_id UUID;

UPDATE public.github_connection_events e
SET installation_record_id = i.id
FROM public.github_installations i
WHERE e.installation_record_id IS NULL 
  AND e.installation_id = i.github_installation_id 
  AND e.installation_id IS NOT NULL;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'fk_github_events_installation_record_id'
    ) THEN
        ALTER TABLE public.github_connection_events 
        ADD CONSTRAINT fk_github_events_installation_record_id 
        FOREIGN KEY (installation_record_id) REFERENCES public.github_installations(id) ON DELETE SET NULL;
    END IF;
EXCEPTION
    WHEN OTHERS THEN NULL;
END $$;

-- 2. Indexes for Ultra-Fast Joins & Cascade lookups
CREATE INDEX IF NOT EXISTS idx_github_repositories_conn_id ON public.github_repositories(connection_id);
CREATE INDEX IF NOT EXISTS idx_github_repositories_inst_rec_id ON public.github_repositories(installation_record_id);
CREATE INDEX IF NOT EXISTS idx_github_repositories_user_conn ON public.github_repositories(user_id, connection_id);
CREATE INDEX IF NOT EXISTS idx_github_sessions_conn_id ON public.github_connection_sessions(connection_id);
CREATE INDEX IF NOT EXISTS idx_github_events_inst_rec_id ON public.github_connection_events(installation_record_id);
CREATE INDEX IF NOT EXISTS idx_github_connections_active_inst ON public.github_connections(active_installation_id);

-- 3. Automated Synchronization Triggers

-- 3A. Trigger: Sync Installation Lifecycle to Parent Connection
CREATE OR REPLACE FUNCTION public.fn_sync_installation_lifecycle()
RETURNS TRIGGER AS $$
BEGIN
    IF (TG_OP = 'DELETE') THEN
        UPDATE public.github_connections
        SET active_installation_id = NULL,
            app_installation_status = 'NOT_INSTALLED',
            connection_status = 'INCOMPLETE',
            updated_at = NOW()
        WHERE id = OLD.connection_id;
        RETURN OLD;
    ELSIF (TG_OP = 'INSERT' OR TG_OP = 'UPDATE') THEN
        IF NEW.installation_status = 'ACTIVE' THEN
            UPDATE public.github_connections
            SET active_installation_id = NEW.github_installation_id,
                app_installation_status = 'INSTALLED',
                connection_status = 'CONNECTED',
                last_verified_at = NOW(),
                updated_at = NOW()
            WHERE id = NEW.connection_id;
        ELSIF NEW.installation_status IN ('UNINSTALLED', 'REVOKED', 'SUSPENDED') THEN
            UPDATE public.github_connections
            SET active_installation_id = NULL,
                app_installation_status = 'NOT_INSTALLED',
                connection_status = 'INCOMPLETE',
                updated_at = NOW()
            WHERE id = NEW.connection_id;
        END IF;
        RETURN NEW;
    END IF;
    RETURN NULL;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

DROP TRIGGER IF EXISTS trg_sync_installation_lifecycle ON public.github_installations;
CREATE TRIGGER trg_sync_installation_lifecycle
    AFTER INSERT OR UPDATE OR DELETE ON public.github_installations
    FOR EACH ROW
    EXECUTE FUNCTION public.fn_sync_installation_lifecycle();

-- 3B. Trigger: Auto-populate Repository connection_id & user_id
CREATE OR REPLACE FUNCTION public.fn_sync_repository_connection()
RETURNS TRIGGER AS $$
DECLARE
    v_conn_id UUID;
    v_user_id TEXT;
BEGIN
    IF NEW.is_private IS NULL AND NEW.private IS NOT NULL THEN
        NEW.is_private := NEW.private;
    ELSIF NEW.private IS NULL AND NEW.is_private IS NOT NULL THEN
        NEW.private := NEW.is_private;
    END IF;

    IF NEW.connection_id IS NULL OR NEW.user_id IS NULL THEN
        SELECT connection_id, user_id INTO v_conn_id, v_user_id
        FROM public.github_installations
        WHERE id = NEW.installation_record_id 
           OR id = NEW.installation_id 
           OR (github_installation_id = NEW.github_installation_id AND github_installation_id IS NOT NULL)
        LIMIT 1;

        IF NEW.connection_id IS NULL AND v_conn_id IS NOT NULL THEN
            NEW.connection_id := v_conn_id;
        END IF;
        IF NEW.user_id IS NULL AND v_user_id IS NOT NULL THEN
            NEW.user_id := v_user_id;
        END IF;
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_sync_repository_connection ON public.github_repositories;
CREATE TRIGGER trg_sync_repository_connection
    BEFORE INSERT OR UPDATE ON public.github_repositories
    FOR EACH ROW
    EXECUTE FUNCTION public.fn_sync_repository_connection();

-- 4. High-Speed Unified Composite Views

-- 4A. Unified Connections View with Nested Repositories (Single Query)
CREATE OR REPLACE VIEW public.v_user_github_connections WITH (security_invoker = true) AS
SELECT 
    c.id,
    c.user_id,
    c.github_user_id,
    c.github_username,
    c.github_display_name,
    c.github_avatar_url,
    c.oauth_status,
    c.app_installation_status,
    c.connection_status,
    c.active_installation_id,
    c.last_verified_at,
    c.created_at,
    c.updated_at,
    -- Active installation metadata
    i.id AS installation_record_id,
    i.github_account_id,
    i.github_account_login,
    i.github_account_type,
    COALESCE(i.installation_status, 'NOT_INSTALLED') AS installation_status,
    i.repository_selection,
    i.installed_at,
    -- Aggregated Repository Metrics & Array
    COALESCE(r_agg.repo_count, 0) AS repository_count,
    COALESCE(r_agg.repositories, '[]'::jsonb) AS repositories
FROM public.github_connections c
LEFT JOIN public.github_installations i 
    ON (i.connection_id = c.id AND i.installation_status = 'ACTIVE')
    OR (c.active_installation_id IS NOT NULL AND i.github_installation_id = c.active_installation_id)
LEFT JOIN LATERAL (
    SELECT 
        COUNT(r.id)::int AS repo_count,
        COALESCE(
            jsonb_agg(
                jsonb_build_object(
                    'id', r.id,
                    'connection_id', r.connection_id,
                    'github_repository_id', r.github_repository_id,
                    'repository_name', r.repository_name,
                    'full_name', r.full_name,
                    'owner_login', r.owner_login,
                    'private', COALESCE(r.private, r.is_private, false),
                    'is_private', COALESCE(r.is_private, r.private, false),
                    'default_branch', r.default_branch,
                    'access_status', r.access_status,
                    'permissions', r.permissions,
                    'created_at', r.created_at,
                    'updated_at', r.updated_at
                ) ORDER BY r.full_name ASC
            ) FILTER (WHERE r.id IS NOT NULL),
            '[]'::jsonb
        ) AS repositories
    FROM public.github_repositories r
    WHERE r.connection_id = c.id 
       OR (i.id IS NOT NULL AND (r.installation_record_id = i.id OR r.installation_id = i.id))
       OR (c.active_installation_id IS NOT NULL AND r.github_installation_id = c.active_installation_id)
) r_agg ON true;

-- 4B. Unified Flattened Repositories View
CREATE OR REPLACE VIEW public.v_user_github_repositories WITH (security_invoker = true) AS
SELECT 
    r.id,
    r.connection_id,
    r.installation_record_id,
    r.user_id,
    r.github_installation_id,
    r.github_repository_id,
    r.repository_name,
    r.full_name,
    r.owner_login,
    COALESCE(r.private, r.is_private, false) AS private,
    COALESCE(r.is_private, r.private, false) AS is_private,
    r.default_branch,
    r.access_status,
    r.permissions,
    r.created_at,
    r.updated_at,
    c.github_username,
    c.github_avatar_url,
    c.connection_status
FROM public.github_repositories r
LEFT JOIN public.github_connections c ON r.connection_id = c.id;

-- 5. Atomic Multi-Table CRUD Stored Procedures

-- 5A. Upsert Connection
CREATE OR REPLACE FUNCTION public.fn_upsert_github_connection(
    p_user_id TEXT,
    p_github_user_id BIGINT,
    p_github_username TEXT,
    p_github_display_name TEXT DEFAULT NULL,
    p_github_avatar_url TEXT DEFAULT NULL,
    p_oauth_status TEXT DEFAULT 'AUTHENTICATED'
)
RETURNS public.github_connections AS $$
DECLARE
    v_record public.github_connections;
BEGIN
    INSERT INTO public.github_connections (
        user_id,
        github_user_id,
        github_username,
        github_display_name,
        github_avatar_url,
        oauth_status,
        updated_at
    ) VALUES (
        p_user_id,
        p_github_user_id,
        p_github_username,
        p_github_display_name,
        p_github_avatar_url,
        p_oauth_status,
        NOW()
    )
    ON CONFLICT (user_id, github_user_id) DO UPDATE SET
        github_username = EXCLUDED.github_username,
        github_display_name = COALESCE(EXCLUDED.github_display_name, public.github_connections.github_display_name),
        github_avatar_url = COALESCE(EXCLUDED.github_avatar_url, public.github_connections.github_avatar_url),
        oauth_status = EXCLUDED.oauth_status,
        updated_at = NOW()
    RETURNING * INTO v_record;

    RETURN v_record;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- 5B. Sync Installation and Repositories Atomically
CREATE OR REPLACE FUNCTION public.fn_sync_installation_and_repositories(
    p_connection_id UUID,
    p_user_id TEXT,
    p_installation_id BIGINT,
    p_account_id BIGINT,
    p_account_login TEXT,
    p_account_type TEXT DEFAULT 'User',
    p_repository_selection TEXT DEFAULT 'all',
    p_permissions JSONB DEFAULT '{}'::jsonb,
    p_repositories JSONB DEFAULT '[]'::jsonb
)
RETURNS JSONB AS $$
DECLARE
    v_inst_id UUID;
    v_repo JSONB;
    v_saved_count INT := 0;
BEGIN
    -- Upsert installation
    INSERT INTO public.github_installations (
        connection_id,
        user_id,
        github_installation_id,
        installation_id,
        github_account_id,
        github_account_login,
        github_account_type,
        installation_status,
        repository_selection,
        permissions,
        installed_at,
        last_verified_at,
        updated_at
    ) VALUES (
        p_connection_id,
        p_user_id,
        p_installation_id,
        p_installation_id,
        p_account_id,
        p_account_login,
        p_account_type,
        'ACTIVE',
        p_repository_selection,
        p_permissions,
        NOW(),
        NOW(),
        NOW()
    )
    ON CONFLICT (github_installation_id) DO UPDATE SET
        connection_id = EXCLUDED.connection_id,
        user_id = EXCLUDED.user_id,
        github_account_login = EXCLUDED.github_account_login,
        installation_status = 'ACTIVE',
        repository_selection = EXCLUDED.repository_selection,
        permissions = EXCLUDED.permissions,
        last_verified_at = NOW(),
        updated_at = NOW()
    RETURNING id INTO v_inst_id;

    -- Upsert repositories
    IF jsonb_array_length(p_repositories) > 0 THEN
        FOR v_repo IN SELECT * FROM jsonb_array_elements(p_repositories)
        LOOP
            INSERT INTO public.github_repositories (
                connection_id,
                installation_record_id,
                installation_id,
                github_installation_id,
                user_id,
                github_repository_id,
                repository_id,
                repository_name,
                full_name,
                owner_login,
                private,
                is_private,
                default_branch,
                permissions,
                access_status,
                updated_at
            ) VALUES (
                p_connection_id,
                v_inst_id,
                v_inst_id,
                p_installation_id,
                p_user_id,
                (v_repo->>'id')::bigint,
                (v_repo->>'id')::bigint,
                v_repo->>'name',
                v_repo->>'full_name',
                COALESCE(v_repo->'owner'->>'login', split_part(v_repo->>'full_name', '/', 1)),
                COALESCE((v_repo->>'private')::boolean, false),
                COALESCE((v_repo->>'private')::boolean, false),
                COALESCE(v_repo->>'default_branch', 'main'),
                COALESCE(v_repo->'permissions', '{}'::jsonb),
                'ACTIVE',
                NOW()
            )
            ON CONFLICT (github_repository_id) DO UPDATE SET
                connection_id = EXCLUDED.connection_id,
                installation_record_id = EXCLUDED.installation_record_id,
                installation_id = EXCLUDED.installation_id,
                github_installation_id = EXCLUDED.github_installation_id,
                user_id = EXCLUDED.user_id,
                repository_name = EXCLUDED.repository_name,
                full_name = EXCLUDED.full_name,
                owner_login = EXCLUDED.owner_login,
                private = EXCLUDED.private,
                is_private = EXCLUDED.is_private,
                default_branch = EXCLUDED.default_branch,
                permissions = EXCLUDED.permissions,
                access_status = 'ACTIVE',
                updated_at = NOW();

            v_saved_count := v_saved_count + 1;
        END LOOP;
    END IF;

    -- Audit event
    INSERT INTO public.github_connection_events (
        user_id,
        connection_id,
        installation_record_id,
        installation_id,
        event_type,
        event_status,
        stage,
        description,
        metadata
    ) VALUES (
        p_user_id,
        p_connection_id,
        v_inst_id,
        p_installation_id,
        'REPOSITORY_SYNC_SUCCEEDED',
        'SUCCESS',
        'REPOSITORY_AUTHORIZATION',
        format('Synchronized %s repositories for installation %s', v_saved_count, p_installation_id),
        jsonb_build_object('count', v_saved_count, 'login', p_account_login)
    );

    RETURN jsonb_build_object(
        'status', 'success',
        'installation_record_id', v_inst_id,
        'repositories_count', v_saved_count
    );
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- 5C. Uninstall App Programmatically and Cascadingly Clean Up
CREATE OR REPLACE FUNCTION public.fn_uninstall_github_app(
    p_user_id TEXT,
    p_installation_id BIGINT
)
RETURNS JSONB AS $$
DECLARE
    v_conn_id UUID;
    v_inst_id UUID;
    v_deleted_repos INT := 0;
BEGIN
    SELECT id, connection_id INTO v_inst_id, v_conn_id
    FROM public.github_installations
    WHERE github_installation_id = p_installation_id 
      AND (user_id = p_user_id OR user_id = auth.uid()::text)
    LIMIT 1;

    -- If not found by user filter, fallback to matching by installation_id directly
    IF v_inst_id IS NULL THEN
        SELECT id, connection_id INTO v_inst_id, v_conn_id
        FROM public.github_installations
        WHERE github_installation_id = p_installation_id
        LIMIT 1;
    END IF;

    -- Delete authorized repositories for this installation
    WITH deleted AS (
        DELETE FROM public.github_repositories
        WHERE github_installation_id = p_installation_id
           OR (v_inst_id IS NOT NULL AND (installation_record_id = v_inst_id OR installation_id = v_inst_id))
        RETURNING id
    )
    SELECT count(*)::int INTO v_deleted_repos FROM deleted;

    -- Mark or delete installation record
    IF v_inst_id IS NOT NULL THEN
        DELETE FROM public.github_installations WHERE id = v_inst_id;
    ELSE
        DELETE FROM public.github_installations WHERE github_installation_id = p_installation_id;
    END IF;

    -- Trigger trg_sync_installation_lifecycle automatically updates github_connections,
    -- but we enforce it here explicitly as a fallback safety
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

    -- Audit event
    INSERT INTO public.github_connection_events (
        user_id,
        connection_id,
        installation_id,
        event_type,
        event_status,
        stage,
        description,
        metadata
    ) VALUES (
        p_user_id,
        v_conn_id,
        p_installation_id,
        'INSTALLATION_REVOKED',
        'SUCCESS',
        'APP_INSTALLATION',
        format('Uninstalled GitHub App installation %s and cleared %s repositories', p_installation_id, v_deleted_repos),
        jsonb_build_object('installation_id', p_installation_id, 'repos_cleared', v_deleted_repos)
    );

    RETURN jsonb_build_object(
        'status', 'success',
        'installation_id', p_installation_id,
        'repos_cleared', v_deleted_repos
    );
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- 5D. Purge a single connection and all cascading entities
CREATE OR REPLACE FUNCTION public.fn_purge_connection(
    p_user_id TEXT,
    p_connection_id UUID
)
RETURNS JSONB AS $$
DECLARE
    v_deleted_count INT := 0;
BEGIN
    -- Deleting the parent connection triggers ON DELETE CASCADE for all installations,
    -- repositories, sessions, and events linked to it
    WITH deleted AS (
        DELETE FROM public.github_connections
        WHERE id = p_connection_id 
          AND (user_id = p_user_id OR user_id = auth.uid()::text)
        RETURNING id
    )
    SELECT count(*)::int INTO v_deleted_count FROM deleted;

    RETURN jsonb_build_object(
        'status', 'success',
        'connection_id', p_connection_id,
        'deleted', (v_deleted_count > 0)
    );
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- 5E. Clean slate: Purge all GitHub data for a user
CREATE OR REPLACE FUNCTION public.fn_purge_all_user_github_data(
    p_user_id TEXT
)
RETURNS JSONB AS $$
DECLARE
    v_conn_count INT := 0;
BEGIN
    WITH deleted AS (
        DELETE FROM public.github_connections
        WHERE user_id = p_user_id OR user_id = auth.uid()::text
        RETURNING id
    )
    SELECT count(*)::int INTO v_conn_count FROM deleted;

    -- Clean up any orphaned rows without connection_id
    DELETE FROM public.github_installations WHERE user_id = p_user_id OR user_id = auth.uid()::text;
    DELETE FROM public.github_repositories WHERE user_id = p_user_id OR user_id = auth.uid()::text;
    DELETE FROM public.github_connection_sessions WHERE user_id = p_user_id OR user_id = auth.uid()::text;

    RETURN jsonb_build_object(
        'status', 'success',
        'connections_purged', v_conn_count
    );
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- 6. Permissions and PostgREST Reload
GRANT SELECT ON public.v_user_github_connections TO authenticated, anon, service_role;
GRANT SELECT ON public.v_user_github_repositories TO authenticated, anon, service_role;

GRANT EXECUTE ON FUNCTION public.fn_upsert_github_connection TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.fn_sync_installation_and_repositories TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.fn_uninstall_github_app TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.fn_purge_connection TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.fn_purge_all_user_github_data TO authenticated, service_role;

NOTIFY pgrst, 'reload schema';

