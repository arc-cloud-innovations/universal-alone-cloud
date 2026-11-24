-- ============================================================================
-- ALONE Enterprise Unified Intelligence Database Schema
-- Migration: 20261139_alone_unified_intelligence_schema.sql
-- Project: rikhxcqwtnljurvrulyv (ALONE)
-- Architecture: 10 Intelligence Domains
--   D01: Identity & Access (user_profiles, user_devices views)
--   D02: Conversation Intelligence (conversation_state, conversation_entities, conversation_references, conversation_summaries, conversation_events)
--   D04: Memory Intelligence (memory_sources, memory_embeddings, memory_retrieval_logs)
--   D05: General Knowledge Base (knowledge_entities, knowledge_entity_aliases, knowledge_facts, knowledge_relationships)
--   D06: Retrieval & RAG Diagnostics (retrieval_requests, retrieval_results)
--   D07: Research & Evidence (research_tasks, research_sources, research_evidence)
--   D08: Truth Verification (generated_claims, claim_evidence, claim_verifications)
--   D09: Agent & Tool Executions (tool_executions)
--   D10: Model Inference & Continuous Learning (model_runs, training_trajectories)
-- ============================================================================

-- Ensure vector extension is available
CREATE EXTENSION IF NOT EXISTS vector;

-- ----------------------------------------------------------------------------
-- DOMAIN 01: IDENTITY & ACCESS VIEWS (Backward Compatibility)
-- ----------------------------------------------------------------------------
CREATE OR REPLACE VIEW public.user_profiles AS
SELECT 
    id,
    full_name AS display_name,
    email,
    avatar_url,
    fcm_token,
    device_model,
    auth_provider,
    updated_at
FROM public.profiles;

CREATE OR REPLACE VIEW public.user_devices AS
SELECT 
    id,
    user_id,
    device_id,
    device_name,
    platform,
    device_role,
    authorization_status AS status,
    approved_at,
    last_seen_at,
    created_at
FROM public.authorized_devices;

-- ----------------------------------------------------------------------------
-- DOMAIN 02: CONVERSATION INTELLIGENCE
-- ----------------------------------------------------------------------------

-- 1. Conversation State (Singleton per conversation tracking active context)
CREATE TABLE IF NOT EXISTS public.conversation_state (
    conversation_id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL,
    active_entity_id TEXT,
    active_entity_name TEXT,
    active_topic TEXT,
    last_message_id TEXT,
    state_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_conv_state_user
    ON public.conversation_state(user_id, updated_at DESC);

-- 2. Conversation Entities (Tracking all entities mentioned in a chat)
CREATE TABLE IF NOT EXISTS public.conversation_entities (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id TEXT NOT NULL,
    user_id TEXT NOT NULL,
    entity_id TEXT,
    entity_name TEXT NOT NULL,
    category TEXT NOT NULL DEFAULT 'COMPANY',
    mention_count INT NOT NULL DEFAULT 1,
    first_mentioned_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_mentioned_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    UNIQUE(conversation_id, entity_name)
);

CREATE INDEX IF NOT EXISTS idx_conv_entities_lookup
    ON public.conversation_entities(conversation_id, last_mentioned_at DESC);

-- 3. Conversation References (Pronoun and follow-up coreference audit)
CREATE TABLE IF NOT EXISTS public.conversation_references (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id TEXT NOT NULL,
    user_id TEXT NOT NULL,
    message_id TEXT,
    reference_text TEXT NOT NULL, -- e.g. "it", "its current CEO", "that company"
    resolved_entity_id TEXT,
    resolved_entity_name TEXT NOT NULL,
    confidence FLOAT NOT NULL DEFAULT 0.95,
    resolution_type TEXT NOT NULL DEFAULT 'COGNITIVE_CORE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_conv_refs_conv
    ON public.conversation_references(conversation_id, created_at DESC);

-- 4. Conversation Summaries (Compressed context windows covering message sequences)
CREATE TABLE IF NOT EXISTS public.conversation_summaries (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id TEXT NOT NULL,
    user_id TEXT NOT NULL,
    summary TEXT NOT NULL,
    key_points JSONB NOT NULL DEFAULT '[]'::jsonb,
    covered_until_sequence INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_conv_summaries_conv
    ON public.conversation_summaries(conversation_id, created_at DESC);

-- 5. Conversation Events (Topic switches, cognitive routing, lifecycle events)
CREATE TABLE IF NOT EXISTS public.conversation_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id TEXT NOT NULL,
    user_id TEXT NOT NULL,
    event_type TEXT NOT NULL, -- 'TOPIC_SWITCH', 'ENTITY_LOCKED', 'RESEARCH_TRIGGERED', 'ACTION_EXECUTED'
    payload JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_conv_events_conv
    ON public.conversation_events(conversation_id, created_at DESC);

-- ----------------------------------------------------------------------------
-- DOMAIN 04: MEMORY INTELLIGENCE (PROVENANCE & RETRIEVAL LOGGING)
-- ----------------------------------------------------------------------------

-- 1. Memory Provenance Links
CREATE TABLE IF NOT EXISTS public.memory_sources (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    memory_id TEXT NOT NULL,
    user_id TEXT NOT NULL,
    conversation_id TEXT,
    message_id TEXT,
    provenance_type TEXT NOT NULL DEFAULT 'USER_EXPLICIT', -- 'USER_EXPLICIT', 'INFERRED_PREFERENCE', 'AGENT_TASK'
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_memory_sources_mem
    ON public.memory_sources(memory_id);

-- 2. Memory Embeddings Table
CREATE TABLE IF NOT EXISTS public.memory_embeddings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    memory_id TEXT NOT NULL UNIQUE,
    user_id TEXT NOT NULL,
    embedding vector(384),
    model_version TEXT NOT NULL DEFAULT 'all-MiniLM-L6-v2',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_memory_embeddings_hnsw
    ON public.memory_embeddings
    USING hnsw (embedding vector_cosine_ops)
    WITH (m = 16, ef_construction = 64);

-- 3. Memory Retrieval Diagnostic Logs
CREATE TABLE IF NOT EXISTS public.memory_retrieval_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    conversation_id TEXT,
    query TEXT NOT NULL,
    retrieved_memory_ids JSONB NOT NULL DEFAULT '[]'::jsonb,
    similarity_scores JSONB NOT NULL DEFAULT '[]'::jsonb,
    latency_ms FLOAT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_mem_retrieval_user
    ON public.memory_retrieval_logs(user_id, created_at DESC);

-- ----------------------------------------------------------------------------
-- DOMAIN 05: GENERAL KNOWLEDGE BASE (AKAI CANONICAL GROUNDING)
-- ----------------------------------------------------------------------------

-- 1. Knowledge Entities (Companies, People, Technologies, Concepts)
CREATE TABLE IF NOT EXISTS public.knowledge_entities (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    canonical_name TEXT NOT NULL UNIQUE,
    category TEXT NOT NULL DEFAULT 'COMPANY', -- 'COMPANY', 'PERSON', 'TECHNOLOGY', 'PRODUCT', 'CONCEPT'
    description TEXT NOT NULL,
    overall_confidence FLOAT NOT NULL DEFAULT 0.95,
    verification_status TEXT NOT NULL DEFAULT 'VERIFIED',
    version INT NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_verified_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_ke_name ON public.knowledge_entities(canonical_name);
CREATE INDEX IF NOT EXISTS idx_ke_cat ON public.knowledge_entities(category);

-- 2. Knowledge Entity Aliases (Normalized lookup for 0ms hit)
CREATE TABLE IF NOT EXISTS public.knowledge_entity_aliases (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    entity_id UUID NOT NULL REFERENCES public.knowledge_entities(id) ON DELETE CASCADE,
    alias TEXT NOT NULL,
    normalized_alias TEXT NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_kea_norm ON public.knowledge_entity_aliases(normalized_alias);

-- 3. Knowledge Facts (Temporal and verifiable individual claims)
CREATE TABLE IF NOT EXISTS public.knowledge_facts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    entity_id UUID NOT NULL REFERENCES public.knowledge_entities(id) ON DELETE CASCADE,
    attribute TEXT NOT NULL, -- 'founders', 'ceo', 'headquarters', 'founded_year', 'services'
    value_text TEXT NOT NULL,
    value_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    confidence FLOAT NOT NULL DEFAULT 0.95,
    verification_status TEXT NOT NULL DEFAULT 'VERIFIED',
    valid_from TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    valid_until TIMESTAMPTZ, -- NULL means currently active
    supporting_sources JSONB NOT NULL DEFAULT '[]'::jsonb,
    last_verified_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE(entity_id, attribute, valid_from)
);

CREATE INDEX IF NOT EXISTS idx_kf_lookup ON public.knowledge_facts(entity_id, attribute);

-- 4. Knowledge Relationships (Graph connections between entities)
CREATE TABLE IF NOT EXISTS public.knowledge_relationships (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    source_entity_id UUID NOT NULL REFERENCES public.knowledge_entities(id) ON DELETE CASCADE,
    target_entity_id UUID NOT NULL REFERENCES public.knowledge_entities(id) ON DELETE CASCADE,
    relationship_type TEXT NOT NULL, -- 'FOUNDER', 'CEO', 'PARENT_COMPANY', 'SUBSIDIARY', 'PRODUCT_OF'
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    valid_from TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    valid_until TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_kr_source ON public.knowledge_relationships(source_entity_id);
CREATE INDEX IF NOT EXISTS idx_kr_target ON public.knowledge_relationships(target_entity_id);

-- ----------------------------------------------------------------------------
-- DOMAIN 07: RESEARCH & EVIDENCE (AKAI PROVENANCE)
-- ----------------------------------------------------------------------------

-- 1. Research Tasks
CREATE TABLE IF NOT EXISTS public.research_tasks (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT,
    conversation_id TEXT,
    query TEXT NOT NULL,
    target_entity TEXT,
    category TEXT NOT NULL DEFAULT 'COMPANY',
    status TEXT NOT NULL DEFAULT 'COMPLETED', -- 'PENDING', 'RESEARCHING', 'VERIFYING', 'COMPLETED', 'FAILED'
    authority_score FLOAT NOT NULL DEFAULT 0.90,
    findings_summary TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    completed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_rt_conv ON public.research_tasks(conversation_id);
CREATE INDEX IF NOT EXISTS idx_rt_entity ON public.research_tasks(target_entity);

-- 2. Research Sources
CREATE TABLE IF NOT EXISTS public.research_sources (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    research_task_id UUID NOT NULL REFERENCES public.research_tasks(id) ON DELETE CASCADE,
    source_name TEXT NOT NULL,
    url TEXT NOT NULL,
    tier TEXT NOT NULL DEFAULT 'TIER_1_PRIMARY', -- 'TIER_1_PRIMARY', 'TIER_2_AUTHORITATIVE', etc.
    raw_snippet TEXT,
    retrieved_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_rs_task ON public.research_sources(research_task_id);

-- 3. Research Evidence (Supporting text passages)
CREATE TABLE IF NOT EXISTS public.research_evidence (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    source_id UUID NOT NULL REFERENCES public.research_sources(id) ON DELETE CASCADE,
    entity_id UUID REFERENCES public.knowledge_entities(id) ON DELETE SET NULL,
    passage TEXT NOT NULL,
    extracted_attribute TEXT,
    confidence FLOAT NOT NULL DEFAULT 0.90,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_re_source ON public.research_evidence(source_id);

-- ----------------------------------------------------------------------------
-- DOMAIN 08: TRUTH VERIFICATION
-- ----------------------------------------------------------------------------

-- 1. Generated Claims
CREATE TABLE IF NOT EXISTS public.generated_claims (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id TEXT,
    message_id TEXT,
    entity_id UUID REFERENCES public.knowledge_entities(id) ON DELETE SET NULL,
    claim_text TEXT NOT NULL,
    attribute TEXT,
    value TEXT,
    confidence FLOAT NOT NULL DEFAULT 0.90,
    verification_status TEXT NOT NULL DEFAULT 'VERIFIED',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_gc_conv ON public.generated_claims(conversation_id);

-- 2. Claim-to-Evidence Junction
CREATE TABLE IF NOT EXISTS public.claim_evidence (
    claim_id UUID NOT NULL REFERENCES public.generated_claims(id) ON DELETE CASCADE,
    evidence_id UUID NOT NULL REFERENCES public.research_evidence(id) ON DELETE CASCADE,
    relationship TEXT NOT NULL DEFAULT 'SUPPORTS', -- 'SUPPORTS', 'REFUTES', 'PARTIALLY_SUPPORTS'
    PRIMARY KEY(claim_id, evidence_id)
);

-- 3. Claim Verifications
CREATE TABLE IF NOT EXISTS public.claim_verifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    claim_id UUID NOT NULL REFERENCES public.generated_claims(id) ON DELETE CASCADE,
    status TEXT NOT NULL DEFAULT 'VERIFIED', -- 'VERIFIED', 'PARTIALLY_VERIFIED', 'CONTRADICTED', 'UNVERIFIED', 'OUTDATED'
    verifier TEXT NOT NULL DEFAULT 'AKAI_TRUTH_VERIFIER',
    rationale TEXT,
    verified_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ----------------------------------------------------------------------------
-- DOMAIN 06: RETRIEVAL & RAG DIAGNOSTICS
-- ----------------------------------------------------------------------------

-- 1. Retrieval Requests
CREATE TABLE IF NOT EXISTS public.retrieval_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id TEXT,
    user_id TEXT,
    query TEXT NOT NULL,
    retrieval_route TEXT NOT NULL, -- 'SEMANTIC_RAG', 'GENERAL_KNOWLEDGE', 'LIVE_WEB', 'DEVICE_ACTION'
    active_entity TEXT,
    filters_applied JSONB NOT NULL DEFAULT '{}'::jsonb,
    candidate_count INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_rr_conv ON public.retrieval_requests(conversation_id, created_at DESC);

-- 2. Retrieval Results
CREATE TABLE IF NOT EXISTS public.retrieval_results (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    request_id UUID NOT NULL REFERENCES public.retrieval_requests(id) ON DELETE CASCADE,
    source_record_id TEXT,
    source_table TEXT NOT NULL, -- 'user_rag_memories', 'knowledge_facts', 'research_evidence'
    rank INT NOT NULL,
    similarity_score FLOAT,
    accepted BOOLEAN NOT NULL DEFAULT TRUE,
    relevance_reason TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_rres_req ON public.retrieval_results(request_id, rank);

-- ----------------------------------------------------------------------------
-- DOMAIN 09 & 10: AGENT EXECUTIONS & MODEL INFERENCE LOGS
-- ----------------------------------------------------------------------------

-- 1. Tool Executions (GitHub, device actions, web research)
CREATE TABLE IF NOT EXISTS public.tool_executions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id TEXT,
    user_id TEXT,
    tool_name TEXT NOT NULL,
    parameters JSONB NOT NULL DEFAULT '{}'::jsonb,
    status TEXT NOT NULL DEFAULT 'SUCCESS', -- 'PENDING', 'RUNNING', 'SUCCESS', 'FAILED'
    result JSONB,
    error_message TEXT,
    latency_ms FLOAT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_te_conv ON public.tool_executions(conversation_id, created_at DESC);

-- 2. Model Runs (Inference traceability)
CREATE TABLE IF NOT EXISTS public.model_runs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id TEXT,
    user_id TEXT,
    model_name TEXT NOT NULL,
    prompt_tokens INT,
    completion_tokens INT,
    latency_ms FLOAT,
    routing_reason TEXT,
    intent TEXT,
    decided_answer TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_mr_conv ON public.model_runs(conversation_id, created_at DESC);

-- 3. Training Trajectories (Curated offline SFT/DPO pairs)
CREATE TABLE IF NOT EXISTS public.training_trajectories (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    query TEXT NOT NULL,
    target_entity TEXT,
    gap_state TEXT,
    sources_consulted JSONB NOT NULL DEFAULT '[]'::jsonb,
    verified_facts JSONB NOT NULL DEFAULT '{}'::jsonb,
    final_answer TEXT NOT NULL,
    sft_sample JSONB,
    dpo_pair JSONB,
    review_status TEXT NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_tt_review ON public.training_trajectories(review_status);

-- ----------------------------------------------------------------------------
-- SEED DATA: CANONICAL BASELINE KNOWLEDGE (0ms Retrieval)
-- ----------------------------------------------------------------------------

DO $$
DECLARE
    airtel_id UUID := gen_random_uuid();
    google_id UUID := gen_random_uuid();
    spotify_id UUID := gen_random_uuid();
    reliance_id UUID := gen_random_uuid();
BEGIN
    -- 1. Bharti Airtel
    IF NOT EXISTS (SELECT 1 FROM public.knowledge_entities WHERE canonical_name = 'Bharti Airtel') THEN
        INSERT INTO public.knowledge_entities (id, canonical_name, category, description, overall_confidence, verification_status)
        VALUES (
            airtel_id,
            'Bharti Airtel',
            'COMPANY',
            'Bharti Airtel Limited, commonly known as Airtel, is an Indian multinational telecommunications services company headquartered in New Delhi, India. It operates in 18 countries across South Asia and Africa, providing 4G/5G mobile, fixed-line broadband, and digital television services.',
            0.98,
            'VERIFIED'
        );

        INSERT INTO public.knowledge_entity_aliases (entity_id, alias, normalized_alias)
        VALUES 
            (airtel_id, 'Airtel', 'airtel'),
            (airtel_id, 'Bharti Airtel', 'bhartiairtel'),
            (airtel_id, 'Bharti Airtel Limited', 'bhartiairtellimited'),
            (airtel_id, 'Airtel India', 'airtelindia'),
            (airtel_id, 'Airtel Company', 'airtelcompany');

        INSERT INTO public.knowledge_facts (entity_id, attribute, value_text, confidence, verification_status)
        VALUES 
            (airtel_id, 'founders', 'Sunil Bharti Mittal', 0.98, 'VERIFIED'),
            (airtel_id, 'founded_year', '1995', 0.98, 'VERIFIED'),
            (airtel_id, 'ceo', 'Gopal Vittal (Managing Director & CEO)', 0.96, 'VERIFIED'),
            (airtel_id, 'headquarters', 'New Delhi, India', 0.98, 'VERIFIED'),
            (airtel_id, 'services', 'Telecommunications, 4G/5G mobile networks, high-speed fiber broadband, and digital TV', 0.96, 'VERIFIED');
    END IF;

    -- 2. Google / Alphabet
    IF NOT EXISTS (SELECT 1 FROM public.knowledge_entities WHERE canonical_name = 'Google') THEN
        INSERT INTO public.knowledge_entities (id, canonical_name, category, description, overall_confidence, verification_status)
        VALUES (
            google_id,
            'Google',
            'COMPANY',
            'Google is an American multinational technology corporation specializing in artificial intelligence, search engine technology, online advertising, cloud computing, and computer software under parent Alphabet Inc.',
            0.99,
            'VERIFIED'
        );

        INSERT INTO public.knowledge_entity_aliases (entity_id, alias, normalized_alias)
        VALUES 
            (google_id, 'Google', 'google'),
            (google_id, 'Alphabet', 'alphabet'),
            (google_id, 'Alphabet Inc', 'alphabetinc'),
            (google_id, 'Google LLC', 'googlellc');

        INSERT INTO public.knowledge_facts (entity_id, attribute, value_text, confidence, verification_status)
        VALUES 
            (google_id, 'founders', 'Larry Page and Sergey Brin', 0.99, 'VERIFIED'),
            (google_id, 'founded_year', '1998', 0.99, 'VERIFIED'),
            (google_id, 'ceo', 'Sundar Pichai', 0.99, 'VERIFIED'),
            (google_id, 'headquarters', 'Mountain View, California, United States', 0.99, 'VERIFIED');
    END IF;

    -- 3. Spotify
    IF NOT EXISTS (SELECT 1 FROM public.knowledge_entities WHERE canonical_name = 'Spotify') THEN
        INSERT INTO public.knowledge_entities (id, canonical_name, category, description, overall_confidence, verification_status)
        VALUES (
            spotify_id,
            'Spotify',
            'COMPANY',
            'Spotify is a global audio streaming and media services provider founded in 2006 by Daniel Ek and Martin Lorentzon in Stockholm, Sweden.',
            0.99,
            'VERIFIED'
        );

        INSERT INTO public.knowledge_entity_aliases (entity_id, alias, normalized_alias)
        VALUES 
            (spotify_id, 'Spotify', 'spotify'),
            (spotify_id, 'Spotify Technology', 'spotifytechnology');

        INSERT INTO public.knowledge_facts (entity_id, attribute, value_text, confidence, verification_status)
        VALUES 
            (spotify_id, 'founders', 'Daniel Ek and Martin Lorentzon', 0.99, 'VERIFIED'),
            (spotify_id, 'founded_year', '2006', 0.99, 'VERIFIED'),
            (spotify_id, 'ceo', 'Daniel Ek', 0.99, 'VERIFIED'),
            (spotify_id, 'headquarters', 'Stockholm, Sweden', 0.99, 'VERIFIED');
    END IF;

    -- 4. Reliance Industries
    IF NOT EXISTS (SELECT 1 FROM public.knowledge_entities WHERE canonical_name = 'Reliance Industries') THEN
        INSERT INTO public.knowledge_entities (id, canonical_name, category, description, overall_confidence, verification_status)
        VALUES (
            reliance_id,
            'Reliance Industries',
            'COMPANY',
            'Reliance Industries Limited is an Indian multinational conglomerate headquartered in Mumbai, India, founded by Dhirubhai Ambani, with businesses in energy, petrochemicals, telecommunications (Jio), retail, and media.',
            0.99,
            'VERIFIED'
        );

        INSERT INTO public.knowledge_entity_aliases (entity_id, alias, normalized_alias)
        VALUES 
            (reliance_id, 'Reliance', 'reliance'),
            (reliance_id, 'Reliance Industries', 'relianceindustries'),
            (reliance_id, 'RIL', 'ril');

        INSERT INTO public.knowledge_facts (entity_id, attribute, value_text, confidence, verification_status)
        VALUES 
            (reliance_id, 'founders', 'Dhirubhai Ambani', 0.99, 'VERIFIED'),
            (reliance_id, 'founded_year', '1958', 0.99, 'VERIFIED'),
            (reliance_id, 'ceo', 'Mukesh Ambani (Chairman & Managing Director)', 0.99, 'VERIFIED'),
            (reliance_id, 'headquarters', 'Mumbai, Maharashtra, India', 0.99, 'VERIFIED');
    END IF;
END $$;

-- ----------------------------------------------------------------------------
-- SECURITY & ROW LEVEL SECURITY (RLS) POLICIES
-- ----------------------------------------------------------------------------

-- Enable RLS on all user-owned tables
ALTER TABLE public.conversation_state ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.conversation_entities ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.conversation_references ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.conversation_summaries ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.conversation_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.memory_sources ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.memory_embeddings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.memory_retrieval_logs ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.research_tasks ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.retrieval_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.retrieval_results ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.tool_executions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.model_runs ENABLE ROW LEVEL SECURITY;

-- Enable RLS on General Knowledge Base
ALTER TABLE public.knowledge_entities ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.knowledge_entity_aliases ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.knowledge_facts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.knowledge_relationships ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.research_sources ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.research_evidence ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.generated_claims ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.claim_evidence ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.claim_verifications ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.training_trajectories ENABLE ROW LEVEL SECURITY;

-- Service Role Full Access Grants
GRANT ALL ON ALL TABLES IN SCHEMA public TO service_role;
GRANT ALL ON ALL SEQUENCES IN SCHEMA public TO service_role;

-- Public / Authenticated Read on General Knowledge
GRANT SELECT ON public.knowledge_entities TO anon, authenticated;
GRANT SELECT ON public.knowledge_entity_aliases TO anon, authenticated;
GRANT SELECT ON public.knowledge_facts TO anon, authenticated;
GRANT SELECT ON public.knowledge_relationships TO anon, authenticated;
GRANT SELECT ON public.research_sources TO anon, authenticated;
GRANT SELECT ON public.research_evidence TO anon, authenticated;

-- Service role bypass policies
CREATE POLICY "service_role_conv_state" ON public.conversation_state FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY "service_role_conv_entities" ON public.conversation_entities FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY "service_role_conv_refs" ON public.conversation_references FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY "service_role_conv_summaries" ON public.conversation_summaries FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY "service_role_conv_events" ON public.conversation_events FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY "service_role_ke" ON public.knowledge_entities FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY "service_role_kea" ON public.knowledge_entity_aliases FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY "service_role_kf" ON public.knowledge_facts FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY "service_role_kr" ON public.knowledge_relationships FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY "service_role_rt" ON public.research_tasks FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY "service_role_rs" ON public.research_sources FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY "service_role_re" ON public.research_evidence FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY "service_role_gc" ON public.generated_claims FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY "service_role_ce" ON public.claim_evidence FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY "service_role_cv" ON public.claim_verifications FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY "service_role_rr" ON public.retrieval_requests FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY "service_role_rres" ON public.retrieval_results FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY "service_role_te" ON public.tool_executions FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY "service_role_mr" ON public.model_runs FOR ALL TO service_role USING (true) WITH CHECK (true);
CREATE POLICY "service_role_tt" ON public.training_trajectories FOR ALL TO service_role USING (true) WITH CHECK (true);

-- User-level RLS policies for tenant isolation
CREATE POLICY "user_own_conv_state" ON public.conversation_state FOR ALL TO authenticated
    USING (auth.uid()::text = user_id) WITH CHECK (auth.uid()::text = user_id);

CREATE POLICY "user_own_conv_entities" ON public.conversation_entities FOR ALL TO authenticated
    USING (auth.uid()::text = user_id) WITH CHECK (auth.uid()::text = user_id);

CREATE POLICY "user_own_conv_refs" ON public.conversation_references FOR ALL TO authenticated
    USING (auth.uid()::text = user_id) WITH CHECK (auth.uid()::text = user_id);

CREATE POLICY "user_own_conv_summaries" ON public.conversation_summaries FOR ALL TO authenticated
    USING (auth.uid()::text = user_id) WITH CHECK (auth.uid()::text = user_id);

CREATE POLICY "user_own_conv_events" ON public.conversation_events FOR ALL TO authenticated
    USING (auth.uid()::text = user_id) WITH CHECK (auth.uid()::text = user_id);

-- General Knowledge Public Read Policies
CREATE POLICY "public_read_ke" ON public.knowledge_entities FOR SELECT TO anon, authenticated USING (true);
CREATE POLICY "public_read_kea" ON public.knowledge_entity_aliases FOR SELECT TO anon, authenticated USING (true);
CREATE POLICY "public_read_kf" ON public.knowledge_facts FOR SELECT TO anon, authenticated USING (true);
CREATE POLICY "public_read_kr" ON public.knowledge_relationships FOR SELECT TO anon, authenticated USING (true);
CREATE POLICY "public_read_rs" ON public.research_sources FOR SELECT TO anon, authenticated USING (true);
CREATE POLICY "public_read_re" ON public.research_evidence FOR SELECT TO anon, authenticated USING (true);

-- ----------------------------------------------------------------------------
-- FAST LOOKUP STORE RPC: Autonomous Knowledge Fast-Path
-- ----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.lookup_verified_knowledge_entity(lookup_name TEXT)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    clean_key TEXT;
    ent_record RECORD;
    facts_json JSONB;
    sources_json JSONB;
BEGIN
    clean_key := lower(regexp_replace(lookup_name, '[^a-zA-Z0-9]', '', 'g'));

    -- Find matching entity by alias or canonical name
    SELECT ke.id, ke.canonical_name, ke.category, ke.description, ke.overall_confidence
    INTO ent_record
    FROM public.knowledge_entities ke
    JOIN public.knowledge_entity_aliases kea ON ke.id = kea.entity_id
    WHERE kea.normalized_alias = clean_key
    LIMIT 1;

    IF ent_record IS NULL THEN
        SELECT ke.id, ke.canonical_name, ke.category, ke.description, ke.overall_confidence
        INTO ent_record
        FROM public.knowledge_entities ke
        WHERE lower(regexp_replace(ke.canonical_name, '[^a-zA-Z0-9]', '', 'g')) = clean_key
        LIMIT 1;
    END IF;

    IF ent_record IS NULL THEN
        RETURN NULL;
    END IF;

    -- Aggregate active facts
    SELECT jsonb_object_agg(attribute, jsonb_build_object(
        'value', value_text,
        'confidence', confidence,
        'verification_status', verification_status
    ))
    INTO facts_json
    FROM public.knowledge_facts
    WHERE entity_id = ent_record.id
      AND (valid_until IS NULL OR valid_until > NOW());

    RETURN jsonb_build_object(
        'entity_id', ent_record.id,
        'canonical_name', ent_record.canonical_name,
        'category', ent_record.category,
        'description', ent_record.description,
        'overall_confidence', ent_record.overall_confidence,
        'facts', COALESCE(facts_json, '{}'::jsonb)
    );
END;
$$;

GRANT EXECUTE ON FUNCTION public.lookup_verified_knowledge_entity(TEXT) TO anon, authenticated, service_role;
