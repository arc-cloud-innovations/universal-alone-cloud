-- Drop GitHub tables from Supabase
DROP TABLE IF EXISTS public.github_repositories CASCADE;
DROP TABLE IF EXISTS public.github_installations CASCADE;
DROP TABLE IF EXISTS public.github_connections CASCADE;
NOTIFY pgrst, 'reload schema';
