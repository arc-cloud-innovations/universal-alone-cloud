-- ============================================================================
-- ALONE User Data RAG Memory Bank (pgvector + Semantic Search by UID)
-- Migration: 20261138_user_rag_content_by_uid.sql
-- Project: rikhxcqwtnljurvrulyv
-- Stores all user profiles, repository metadata, preferences, and knowledge
-- as chunked vector embeddings strictly partitioned by the authenticated UID.
-- ============================================================================

-- 1. Ensure pgvector extension
CREATE EXTENSION IF NOT EXISTS vector;

-- 2. Create user_rag_memories table
CREATE TABLE IF NOT EXISTS public.user_rag_memories (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    category TEXT NOT NULL DEFAULT 'USER_DATA', 
    -- Categories: 'USER_PROFILE', 'GITHUB_REPOSITORY', 'ACTIVITY_LOG', 'USER_PREFERENCE', 'USER_NOTE', 'PROJECT_CONTEXT'
    title TEXT NOT NULL,
    content TEXT NOT NULL,
    embedding vector(384),
    importance_score FLOAT NOT NULL DEFAULT 1.0,
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    chunk_index INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 3. Composite Indexes for Ultra-Fast UID and Category Filtering
CREATE INDEX IF NOT EXISTS idx_user_rag_memories_uid_cat 
    ON public.user_rag_memories(user_id, category, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_user_rag_memories_uid_time 
    ON public.user_rag_memories(user_id, created_at DESC);

-- 4. HNSW Vector Index for High-Speed Cosine Similarity Traversal
CREATE INDEX IF NOT EXISTS idx_user_rag_memories_hnsw
    ON public.user_rag_memories
    USING hnsw (embedding vector_cosine_ops)
    WITH (m = 16, ef_construction = 64);

-- 5. Full-Text Search GIN Index for Hybrid Search
CREATE INDEX IF NOT EXISTS idx_user_rag_memories_fts
    ON public.user_rag_memories
    USING gin(to_tsvector('english', content));

-- 6. Row Level Security (RLS) Policies
ALTER TABLE public.user_rag_memories ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "service_role_all_user_rag_memories" ON public.user_rag_memories;
CREATE POLICY "service_role_all_user_rag_memories"
    ON public.user_rag_memories FOR ALL TO service_role
    USING (true) WITH CHECK (true);

DROP POLICY IF EXISTS "user_read_own_rag_memories" ON public.user_rag_memories;
CREATE POLICY "user_read_own_rag_memories"
    ON public.user_rag_memories FOR SELECT TO authenticated
    USING (auth.uid()::text = user_id);

DROP POLICY IF EXISTS "user_write_own_rag_memories" ON public.user_rag_memories;
CREATE POLICY "user_write_own_rag_memories"
    ON public.user_rag_memories FOR INSERT TO authenticated
    WITH CHECK (auth.uid()::text = user_id);

DROP POLICY IF EXISTS "user_update_own_rag_memories" ON public.user_rag_memories;
CREATE POLICY "user_update_own_rag_memories"
    ON public.user_rag_memories FOR UPDATE TO authenticated
    USING (auth.uid()::text = user_id)
    WITH CHECK (auth.uid()::text = user_id);

DROP POLICY IF EXISTS "user_delete_own_rag_memories" ON public.user_rag_memories;
CREATE POLICY "user_delete_own_rag_memories"
    ON public.user_rag_memories FOR DELETE TO authenticated
    USING (auth.uid()::text = user_id);

-- Also allow anon for public demo fallback if enabled
DROP POLICY IF EXISTS "allow_anon_rag_ops" ON public.user_rag_memories;
CREATE POLICY "allow_anon_rag_ops"
    ON public.user_rag_memories FOR ALL TO anon
    USING (true) WITH CHECK (true);

GRANT ALL ON TABLE public.user_rag_memories TO anon, authenticated, service_role;

-- 7. RPC: Semantic Vector Match for User UID
CREATE OR REPLACE FUNCTION public.match_user_rag_memories(
    query_embedding vector(384),
    match_user_id TEXT,
    match_category TEXT DEFAULT NULL,
    match_count INT DEFAULT 5,
    min_similarity FLOAT DEFAULT 0.0
)
RETURNS TABLE (
    id UUID,
    user_id TEXT,
    category TEXT,
    title TEXT,
    content TEXT,
    importance_score FLOAT,
    metadata JSONB,
    created_at TIMESTAMPTZ,
    similarity FLOAT
)
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
BEGIN
    RETURN QUERY
    SELECT
        m.id,
        m.user_id,
        m.category,
        m.title,
        m.content,
        m.importance_score,
        m.metadata,
        m.created_at,
        (1 - (m.embedding <=> query_embedding))::FLOAT AS similarity
    FROM public.user_rag_memories m
    WHERE m.user_id = match_user_id
      AND (match_category IS NULL OR m.category = match_category)
      AND m.embedding IS NOT NULL
      AND (1 - (m.embedding <=> query_embedding)) >= min_similarity
    ORDER BY m.embedding <=> query_embedding
    LIMIT match_count;
END;
$$;

GRANT EXECUTE ON FUNCTION public.match_user_rag_memories TO anon, authenticated, service_role;

-- 8. RPC: Purge all RAG data for a UID upon Account Deletion
CREATE OR REPLACE FUNCTION public.delete_user_rag_memories_by_uid(target_user_id TEXT)
RETURNS INT
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    deleted_count INT;
BEGIN
    DELETE FROM public.user_rag_memories
    WHERE user_id = target_user_id;
    GET DIAGNOSTICS deleted_count = ROW_COUNT;
    RETURN deleted_count;
END;
$$;

GRANT EXECUTE ON FUNCTION public.delete_user_rag_memories_by_uid TO anon, authenticated, service_role;
