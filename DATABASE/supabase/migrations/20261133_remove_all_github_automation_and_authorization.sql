-- ============================================================================
-- ALONE Database Migration: 20261133_remove_all_github_automation_and_authorization.sql
-- Goal: Retain pure GitHub Authentication (Supabase GoTrue auth.users intact).
-- Drop all GitHub Authorization, GitHub App, Automation, and UGCE tables, views,
-- triggers, and functions.
-- Project: rikhxcqwtnljurvrulyv
-- ============================================================================

-- 1. Drop GitHub Authorization & Automation Tables (Reverse Dependency Order)
DROP TABLE IF EXISTS public.github_issues CASCADE;
DROP TABLE IF EXISTS public.github_pull_requests CASCADE;
DROP TABLE IF EXISTS public.github_projects CASCADE;
DROP TABLE IF EXISTS public.github_organizations CASCADE;
DROP TABLE IF EXISTS public.github_repositories CASCADE;
DROP TABLE IF EXISTS public.github_connection_sessions CASCADE;
DROP TABLE IF EXISTS public.github_connection_events CASCADE;
DROP TABLE IF EXISTS public.github_connection_tickets CASCADE;
DROP TABLE IF EXISTS public.github_webhook_events CASCADE;
DROP TABLE IF EXISTS public.github_installation_attempts CASCADE;
DROP TABLE IF EXISTS public.github_authorization_attempts CASCADE;
DROP TABLE IF EXISTS public.github_user_installations CASCADE;
DROP TABLE IF EXISTS public.github_installations CASCADE;
DROP TABLE IF EXISTS public.github_connections CASCADE;

-- 2. Drop GitHub Cloud Task Execution Tables
DROP TABLE IF EXISTS public.github_task_verifications CASCADE;
DROP TABLE IF EXISTS public.github_task_checkpoints CASCADE;
DROP TABLE IF EXISTS public.github_task_results CASCADE;
DROP TABLE IF EXISTS public.github_task_approvals CASCADE;
DROP TABLE IF EXISTS public.github_task_events CASCADE;
DROP TABLE IF EXISTS public.github_task_logs CASCADE;
DROP TABLE IF EXISTS public.github_cloud_tasks CASCADE;

-- 3. Drop UGCE (Universal GitHub Control Engine) Tables
DROP TABLE IF EXISTS public.ugce_audit_events CASCADE;
DROP TABLE IF EXISTS public.ugce_worker_sessions CASCADE;
DROP TABLE IF EXISTS public.ugce_knowledge_edges CASCADE;
DROP TABLE IF EXISTS public.ugce_knowledge_nodes CASCADE;
DROP TABLE IF EXISTS public.ugce_repository_indexes CASCADE;
DROP TABLE IF EXISTS public.ugce_approvals CASCADE;
DROP TABLE IF EXISTS public.ugce_execution_logs CASCADE;
DROP TABLE IF EXISTS public.ugce_task_checkpoints CASCADE;
DROP TABLE IF EXISTS public.ugce_task_steps CASCADE;
DROP TABLE IF EXISTS public.ugce_tasks CASCADE;

-- 4. Clean up any related functions or triggers if present
DROP FUNCTION IF EXISTS public.purge_github_user_data(UUID) CASCADE;
DROP FUNCTION IF EXISTS public.cleanup_uninstalled_github_repos() CASCADE;
DROP FUNCTION IF EXISTS public.verify_github_connection_ticket(TEXT) CASCADE;

-- 5. Additional Legacy GitHub & Authorization Tables
DROP TABLE IF EXISTS public.github_credentials CASCADE;
DROP TABLE IF EXISTS public.github_authorization_events CASCADE;

-- 6. Clean up Agent Modes & Mode Switch Requests (associated with GITHUB vs GENERAL mode toggle)
DROP TABLE IF EXISTS public.alone_mode_requests CASCADE;
DROP TABLE IF EXISTS public.user_agent_modes CASCADE;

-- 7. Drop Mode Switching Functions and RPCs
DROP FUNCTION IF EXISTS public.switch_alone_mode(UUID, TEXT, TEXT, TEXT) CASCADE;
DROP FUNCTION IF EXISTS public.switch_alone_mode(UUID, TEXT, TEXT) CASCADE;
DROP FUNCTION IF EXISTS public.switch_alone_mode(UUID, TEXT) CASCADE;
