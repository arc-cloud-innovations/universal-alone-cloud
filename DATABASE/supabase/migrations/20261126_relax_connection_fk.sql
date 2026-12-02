-- Migration: 20261126_relax_connection_fk.sql
-- Relax foreign key constraints on connection_id so data saves seamlessly under user_id

ALTER TABLE public.github_issues DROP CONSTRAINT IF EXISTS github_issues_connection_id_fkey;
ALTER TABLE public.github_pull_requests DROP CONSTRAINT IF EXISTS github_pull_requests_connection_id_fkey;
ALTER TABLE public.github_projects DROP CONSTRAINT IF EXISTS github_projects_connection_id_fkey;
ALTER TABLE public.github_organizations DROP CONSTRAINT IF EXISTS github_organizations_connection_id_fkey;

