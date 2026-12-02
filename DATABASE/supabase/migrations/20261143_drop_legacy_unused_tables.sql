-- ==============================================================================
-- ALONE AI ASSISTANT — Drop Obsolete & Unused Legacy Tables
-- Migration: 20261143_drop_legacy_unused_tables.sql
-- Project: rikhxcqwtnljurvrulyv
-- ==============================================================================

-- 1. Drop Legacy Marketing / Landing Website Tables
DROP TABLE IF EXISTS public.contact_submissions CASCADE;
DROP TABLE IF EXISTS public.investor_inquiries CASCADE;

-- 2. Drop Legacy Generic Cloud Tasks
DROP TABLE IF EXISTS public.cloud_tasks CASCADE;

-- 3. Drop Legacy Unused Chat & Messages Tables (superseded by conversation_state & events)
DROP TABLE IF EXISTS public.messages CASCADE;
DROP TABLE IF EXISTS public.conversations CASCADE;

-- 4. Drop Legacy Unused Memory & Embeddings Tables (superseded by user_rag_memories)
DROP TABLE IF EXISTS public.memory_retrieval_logs CASCADE;
DROP TABLE IF EXISTS public.memory_sources CASCADE;
DROP TABLE IF EXISTS public.memory_embeddings CASCADE;
DROP TABLE IF EXISTS public.memories CASCADE;

-- 5. Drop Legacy Unused Research Claims & Retrieval Tables
DROP TABLE IF EXISTS public.claim_verifications CASCADE;
DROP TABLE IF EXISTS public.claim_evidence CASCADE;
DROP TABLE IF EXISTS public.generated_claims CASCADE;
DROP TABLE IF EXISTS public.retrieval_results CASCADE;
DROP TABLE IF EXISTS public.retrieval_requests CASCADE;
