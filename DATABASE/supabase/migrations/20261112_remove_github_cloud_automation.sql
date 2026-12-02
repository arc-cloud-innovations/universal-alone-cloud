-- ============================================================================
-- ALONE Cleanup: Remove GitHub Cloud Automation Schema & RLS Policies
-- Keep Supabase Auth (GitHub Sign-In) intact.
-- Project: rikhxcqwtnljurvrulyv
-- ============================================================================

-- Drop GitHub Cloud Automation tables in reverse dependency order
DROP TABLE IF EXISTS public.github_connection_tickets CASCADE;
-- Drop Webhook audit events
DROP TABLE IF EXISTS public.github_webhook_events CASCADE;
-- Drop CSRF installation attempts
DROP TABLE IF EXISTS public.github_installation_attempts CASCADE;
-- Drop authorized repositories cache
DROP TABLE IF EXISTS public.github_repositories CASCADE;
-- Drop user installations link
DROP TABLE IF EXISTS public.github_user_installations CASCADE;
-- Drop GitHub App installations
DROP TABLE IF EXISTS public.github_installations CASCADE;

