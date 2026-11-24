-- Add created_at column to github_repositories and reload PostgREST schema cache
ALTER TABLE public.github_repositories ADD COLUMN IF NOT EXISTS created_at TIMESTAMPTZ DEFAULT NOW();
NOTIFY pgrst, 'reload schema';

