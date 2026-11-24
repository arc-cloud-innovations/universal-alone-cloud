-- Drop old constraint if any
ALTER TABLE public.github_connections DROP CONSTRAINT IF EXISTS uq_github_connections_user_gh;
ALTER TABLE public.github_connections DROP CONSTRAINT IF EXISTS uq_github_connections_user_github;

-- Add standard unique constraint matching ON CONFLICT (user_id, github_user_id)
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'uq_github_connections_user_github'
    ) THEN
        ALTER TABLE public.github_connections ADD CONSTRAINT uq_github_connections_user_github UNIQUE (user_id, github_user_id);
    END IF;
EXCEPTION
    WHEN OTHERS THEN NULL;
END $$;

NOTIFY pgrst, 'reload schema';
