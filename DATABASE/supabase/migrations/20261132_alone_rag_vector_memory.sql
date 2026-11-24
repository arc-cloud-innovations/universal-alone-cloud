-- ============================================================================
-- ALONE Permanent External Memory Bank (RAG + pgvector)
-- Migration: 20261132_alone_rag_vector_memory.sql
-- Stores every movement, task execution, tool outcome, and project event
-- with vector embeddings and timestamps for Past vs. Present RAG analysis.
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE IF NOT EXISTS public.alone_movement_memories (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    category TEXT NOT NULL DEFAULT 'MOVEMENT', -- MOVEMENT, TASK_OUTCOME, ERROR_DIAGNOSIS, REPO_INSIGHT, USER_PREFERENCE
    repository_full_name TEXT,
    action_name TEXT NOT NULL,
    chunk_index INT NOT NULL DEFAULT 0,
    content TEXT NOT NULL,
    embedding vector(384),
    success_score FLOAT NOT NULL DEFAULT 1.0,
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_alone_memories_user_time
    ON public.alone_movement_memories(user_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_alone_memories_repo
    ON public.alone_movement_memories(user_id, repository_full_name);

CREATE INDEX IF NOT EXISTS idx_alone_memories_embedding
    ON public.alone_movement_memories
    USING ivfflat (embedding vector_cosine_ops)
    WITH (lists = 50);

ALTER TABLE public.alone_movement_memories ENABLE ROW LEVEL SECURITY;

CREATE POLICY service_role_all_alone_memories
    ON public.alone_movement_memories FOR ALL TO service_role
    USING (true) WITH CHECK (true);

CREATE POLICY user_read_own_alone_memories
    ON public.alone_movement_memories FOR SELECT TO authenticated
    USING (auth.uid()::text = user_id);

CREATE POLICY user_write_own_alone_memories
    ON public.alone_movement_memories FOR INSERT TO authenticated
    WITH CHECK (auth.uid()::text = user_id);

-- Fast Cosine Similarity RPC with Past / Present Timestamp Filtering
CREATE OR REPLACE FUNCTION public.match_alone_movement_memories(
    query_embedding vector(384),
    match_user_id TEXT,
    match_repo TEXT DEFAULT NULL,
    since_ts TIMESTAMPTZ DEFAULT NULL,
    until_ts TIMESTAMPTZ DEFAULT NULL,
    match_count INT DEFAULT 5
)
RETURNS TABLE (
    id UUID,
    category TEXT,
    repository_full_name TEXT,
    action_name TEXT,
    content TEXT,
    success_score FLOAT,
    metadata JSONB,
    created_at TIMESTAMPTZ,
    similarity FLOAT
)
LANGUAGE plpgsql
AS $$
BEGIN
    RETURN QUERY
    SELECT
        m.id,
        m.category,
        m.repository_full_name,
        m.action_name,
        m.content,
        m.success_score,
        m.metadata,
        m.created_at,
        1 - (m.embedding <=> query_embedding) AS similarity
    FROM public.alone_movement_memories m
    WHERE m.user_id = match_user_id
      AND (match_repo IS NULL OR m.repository_full_name = match_repo)
      AND (since_ts IS NULL OR m.created_at >= since_ts)
      AND (until_ts IS NULL OR m.created_at <= until_ts)
      AND m.embedding IS NOT NULL
    ORDER BY m.embedding <=> query_embedding
    LIMIT match_count;
END;
$$;

