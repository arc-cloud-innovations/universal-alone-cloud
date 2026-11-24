-- ============================================================================
-- ALONE Zero-Data-Retention Trigger & Clean View for Uninstalled Repositories
-- Migration: 20261122_purge_uninstalled_repositories_trigger.sql
-- ============================================================================

-- 1. Upgrade Trigger to Automatically HARD DELETE Repositories on Uninstall / Delete
CREATE OR REPLACE FUNCTION public.fn_sync_installation_lifecycle()
RETURNS TRIGGER AS $$
BEGIN
    IF (TG_OP = 'DELETE') THEN
        -- Hard purge repositories belonging to this deleted installation
        DELETE FROM public.github_repositories
        WHERE (OLD.github_installation_id IS NOT NULL AND github_installation_id = OLD.github_installation_id)
           OR (OLD.id IS NOT NULL AND (installation_record_id = OLD.id OR installation_id = OLD.id))
           OR (OLD.connection_id IS NOT NULL AND connection_id = OLD.connection_id);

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
            -- Hard purge repositories on uninstall
            DELETE FROM public.github_repositories
            WHERE (NEW.github_installation_id IS NOT NULL AND github_installation_id = NEW.github_installation_id)
               OR (NEW.id IS NOT NULL AND (installation_record_id = NEW.id OR installation_id = NEW.id))
               OR (NEW.connection_id IS NOT NULL AND connection_id = NEW.connection_id);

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

-- 2. Upgrade v_user_github_connections to strictly isolate active repositories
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
    -- Aggregated Repository Metrics & Array (Only if actively installed)
    CASE 
        WHEN c.app_installation_status = 'INSTALLED' AND c.active_installation_id IS NOT NULL THEN COALESCE(r_agg.repo_count, 0)
        ELSE 0 
    END AS repository_count,
    CASE 
        WHEN c.app_installation_status = 'INSTALLED' AND c.active_installation_id IS NOT NULL THEN COALESCE(r_agg.repositories, '[]'::jsonb)
        ELSE '[]'::jsonb
    END AS repositories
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
    WHERE (r.connection_id = c.id AND c.active_installation_id IS NOT NULL)
       OR (i.id IS NOT NULL AND (r.installation_record_id = i.id OR r.installation_id = i.id))
       OR (c.active_installation_id IS NOT NULL AND r.github_installation_id = c.active_installation_id)
) r_agg ON true;

-- 3. Hard-clean any lingering uninstalled repository rows in database
DELETE FROM public.github_repositories
WHERE connection_id IN (
    SELECT id FROM public.github_connections 
    WHERE app_installation_status = 'NOT_INSTALLED' OR active_installation_id IS NULL
) OR github_installation_id NOT IN (
    SELECT github_installation_id FROM public.github_installations 
    WHERE installation_status = 'ACTIVE' AND github_installation_id IS NOT NULL
);

DELETE FROM public.github_installations
WHERE installation_status IN ('UNINSTALLED', 'REVOKED', 'SUSPENDED');

GRANT SELECT ON public.v_user_github_connections TO authenticated, anon, service_role;

NOTIFY pgrst, 'reload schema';

