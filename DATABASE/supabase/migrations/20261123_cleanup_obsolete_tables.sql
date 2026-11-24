-- ============================================================================
-- ALONE Database Optimization: Cleanup of Obsolete & Unused Legacy Tables
-- Migration: 20261123_cleanup_obsolete_tables.sql
-- Project: rikhxcqwtnljurvrulyv
-- ============================================================================

-- 1. Drop obsolete Phase 1 / Phase 2 GitHub temporary CSRF attempt tables
-- Superseded by public.github_connection_sessions
DROP TABLE IF EXISTS public.github_authorization_attempts CASCADE;
DROP TABLE IF EXISTS public.github_installation_attempts CASCADE;

-- 2. Drop obsolete single-use connection ticket and webhook idempotency tables
-- Superseded by direct session token verification & public.github_connection_events
DROP TABLE IF EXISTS public.github_connection_tickets CASCADE;
DROP TABLE IF EXISTS public.github_webhook_events CASCADE;

-- 3. Drop obsolete intermediary join table
-- Superseded by direct foreign key bonding: public.github_installations.connection_id -> public.github_connections.id
DROP TABLE IF EXISTS public.github_user_installations CASCADE;

-- 4. Drop abandoned legacy experimentation tables (0 references across entire codebase)
DROP TABLE IF EXISTS public.github_credentials CASCADE;
DROP TABLE IF EXISTS public.github_authorization_events CASCADE;

