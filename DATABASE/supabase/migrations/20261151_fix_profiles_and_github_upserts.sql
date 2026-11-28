-- 1. Deduplicate github_connections (keep latest per user_id)
DELETE FROM public.github_connections a
USING public.github_connections b
WHERE a.user_id = b.user_id
  AND a.updated_at < b.updated_at;

-- 2. Deduplicate github_repositories (keep latest per user_id + full_name)
DELETE FROM public.github_repositories a
USING public.github_repositories b
WHERE a.user_id = b.user_id
  AND a.full_name = b.full_name
  AND a.updated_at < b.updated_at;

-- 3. Add UNIQUE constraints so repeated logins/syncs update instead of creating duplicates
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'uq_github_connections_user_id'
    ) THEN
        ALTER TABLE public.github_connections
            ADD CONSTRAINT uq_github_connections_user_id UNIQUE (user_id);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'uq_github_repositories_user_full_name'
    ) THEN
        ALTER TABLE public.github_repositories
            ADD CONSTRAINT uq_github_repositories_user_full_name UNIQUE (user_id, full_name);
    END IF;
END $$;

-- 4. Update handle_new_user() trigger to populate all profiles columns including auth_provider & github_*
CREATE OR REPLACE FUNCTION public.handle_new_user()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_provider TEXT;
    v_full_name TEXT;
    v_avatar TEXT;
    v_gh_username TEXT;
    v_gh_id BIGINT;
BEGIN
    v_provider := COALESCE(NEW.raw_app_meta_data->>'provider', 'email');
    v_full_name := COALESCE(
        NEW.raw_user_meta_data->>'full_name',
        NEW.raw_user_meta_data->>'user_name',
        NEW.raw_user_meta_data->>'name',
        split_part(COALESCE(NEW.email, ''), '@', 1)
    );
    v_avatar := COALESCE(NEW.raw_user_meta_data->>'avatar_url', '');
    v_gh_username := COALESCE(
        NEW.raw_user_meta_data->>'user_name',
        NEW.raw_user_meta_data->>'preferred_username',
        ''
    );
    v_gh_id := NULLIF(NEW.raw_user_meta_data->>'provider_id', '')::BIGINT;

    INSERT INTO public.profiles (
        id, email, full_name, avatar_url, auth_provider,
        github_user_id, github_username, github_display_name, github_email, github_avatar_url
    )
    VALUES (
        NEW.id,
        COALESCE(NEW.email, ''),
        v_full_name,
        v_avatar,
        v_provider,
        CASE WHEN v_provider = 'github' THEN v_gh_id ELSE NULL END,
        CASE WHEN v_provider = 'github' THEN v_gh_username ELSE NULL END,
        CASE WHEN v_provider = 'github' THEN v_full_name ELSE NULL END,
        CASE WHEN v_provider = 'github' THEN COALESCE(NEW.email, '') ELSE NULL END,
        CASE WHEN v_provider = 'github' THEN v_avatar ELSE NULL END
    )
    ON CONFLICT (id) DO UPDATE
    SET
        email = CASE WHEN EXCLUDED.email <> '' THEN EXCLUDED.email ELSE public.profiles.email END,
        full_name = CASE WHEN EXCLUDED.full_name <> '' THEN EXCLUDED.full_name ELSE public.profiles.full_name END,
        avatar_url = CASE WHEN EXCLUDED.avatar_url <> '' THEN EXCLUDED.avatar_url ELSE public.profiles.avatar_url END,
        auth_provider = EXCLUDED.auth_provider,
        github_user_id = COALESCE(EXCLUDED.github_user_id, public.profiles.github_user_id),
        github_username = COALESCE(EXCLUDED.github_username, public.profiles.github_username),
        github_display_name = COALESCE(EXCLUDED.github_display_name, public.profiles.github_display_name),
        github_email = COALESCE(EXCLUDED.github_email, public.profiles.github_email),
        github_avatar_url = COALESCE(EXCLUDED.github_avatar_url, public.profiles.github_avatar_url),
        updated_at = NOW();

    RETURN NEW;
EXCEPTION WHEN OTHERS THEN
    RETURN NEW;
END;
$$;
