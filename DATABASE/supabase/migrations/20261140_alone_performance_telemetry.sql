-- Migration 20261140: ALONE Instant Response Intelligence Engine & Performance Telemetry
-- Core Principle: Fast when possible, intelligent when necessary, verified when required.

CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- 1. Request Performance Metrics (Tracks lifecycle timings per request)
CREATE TABLE IF NOT EXISTS public.request_metrics (
    request_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id TEXT NOT NULL,
    user_id TEXT DEFAULT 'anonymous',
    query TEXT NOT NULL,
    intent TEXT NOT NULL,
    routing_path TEXT NOT NULL, -- DIRECT_FAST, FAST_MISTRAL, GENERAL_CONVERSATION, RESEARCH, DEEP_REASONING, CODING, AGENT_EXECUTION
    chosen_model TEXT,
    request_received_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    intent_completed_at TIMESTAMPTZ,
    retrieval_completed_at TIMESTAMPTZ,
    first_token_at TIMESTAMPTZ,
    generation_completed_at TIMESTAMPTZ,
    total_latency_ms DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    ttft_ms DOUBLE PRECISION DEFAULT 0.0,
    intent_ms DOUBLE PRECISION DEFAULT 0.0,
    retrieval_ms DOUBLE PRECISION DEFAULT 0.0,
    generation_ms DOUBLE PRECISION DEFAULT 0.0,
    input_tokens INTEGER DEFAULT 0,
    output_tokens INTEGER DEFAULT 0,
    cache_hit BOOLEAN DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_request_metrics_conv_id ON public.request_metrics (conversation_id);
CREATE INDEX IF NOT EXISTS idx_request_metrics_user_id ON public.request_metrics (user_id);
CREATE INDEX IF NOT EXISTS idx_request_metrics_intent ON public.request_metrics (intent);
CREATE INDEX IF NOT EXISTS idx_request_metrics_routing_path ON public.request_metrics (routing_path);
CREATE INDEX IF NOT EXISTS idx_request_metrics_created_at ON public.request_metrics (created_at DESC);

-- 2. Model Latency Metrics (Inference telemetry per model call)
CREATE TABLE IF NOT EXISTS public.model_latency_metrics (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    request_id UUID REFERENCES public.request_metrics(request_id) ON DELETE CASCADE,
    model_name TEXT NOT NULL,
    prompt_tokens INTEGER DEFAULT 0,
    completion_tokens INTEGER DEFAULT 0,
    ttft_ms DOUBLE PRECISION DEFAULT 0.0,
    tokens_per_second DOUBLE PRECISION DEFAULT 0.0,
    total_latency_ms DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    status TEXT NOT NULL DEFAULT 'SUCCESS', -- SUCCESS, TIMEOUT, ERROR
    error_message TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_model_latency_metrics_model ON public.model_latency_metrics (model_name);
CREATE INDEX IF NOT EXISTS idx_model_latency_metrics_req_id ON public.model_latency_metrics (request_id);

-- 3. Retrieval Latency Metrics (Tracks search / memory latency)
CREATE TABLE IF NOT EXISTS public.retrieval_latency_metrics (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    request_id UUID REFERENCES public.request_metrics(request_id) ON DELETE CASCADE,
    retrieval_type TEXT NOT NULL, -- SUPABASE_RAG, WEB_SEARCH, KNOWLEDGE_BASE, CACHE, ENTITY_LOOKUP
    latency_ms DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    results_count INTEGER DEFAULT 0,
    cache_hit BOOLEAN DEFAULT FALSE,
    query_text TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_retrieval_latency_type ON public.retrieval_latency_metrics (retrieval_type);
CREATE INDEX IF NOT EXISTS idx_retrieval_latency_req_id ON public.retrieval_latency_metrics (request_id);

-- 4. Intelligent Response Cache (Exact-match, canonical entity facts, and verified answers)
CREATE TABLE IF NOT EXISTS public.response_cache (
    cache_key TEXT PRIMARY KEY, -- e.g. fact:google:ceo, greeting:hi, explain:airtel
    normalized_query TEXT NOT NULL,
    entity TEXT,
    attribute TEXT,
    cached_response TEXT NOT NULL,
    metadata JSONB DEFAULT '{}'::jsonb,
    ttl_seconds INTEGER NOT NULL DEFAULT 86400,
    hit_count INTEGER NOT NULL DEFAULT 0,
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_response_cache_expires_at ON public.response_cache (expires_at);
CREATE INDEX IF NOT EXISTS idx_response_cache_entity ON public.response_cache (entity);

-- 5. Conversation Context Cache (Bounded context store per session)
CREATE TABLE IF NOT EXISTS public.conversation_context_cache (
    conversation_id TEXT PRIMARY KEY,
    user_id TEXT DEFAULT 'anonymous',
    active_entity TEXT,
    active_topic TEXT,
    recent_messages JSONB DEFAULT '[]'::jsonb,
    context_budget_used INTEGER DEFAULT 0,
    last_updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_conversation_context_cache_uid ON public.conversation_context_cache (user_id);

-- 6. Request Routing Logs (Audits lightweight classification decisions)
CREATE TABLE IF NOT EXISTS public.request_routing_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    request_id UUID,
    query TEXT NOT NULL,
    classified_intent TEXT NOT NULL,
    confidence DOUBLE PRECISION NOT NULL DEFAULT 1.0,
    fast_path_eligible BOOLEAN NOT NULL DEFAULT FALSE,
    routing_decision TEXT NOT NULL,
    classification_ms DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_routing_logs_intent ON public.request_routing_logs (classified_intent);
CREATE INDEX IF NOT EXISTS idx_routing_logs_decision ON public.request_routing_logs (routing_decision);

-- 7. Streaming Events (Progressive streaming telemetry)
CREATE TABLE IF NOT EXISTS public.streaming_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    request_id UUID,
    conversation_id TEXT,
    event_type TEXT NOT NULL, -- META, FIRST_TOKEN, CHUNK, DONE, ERROR
    elapsed_ms DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    token_count INTEGER DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_streaming_events_req_id ON public.streaming_events (request_id);

-- 8. Background Task Queue (Asynchronous decoupled execution)
CREATE TABLE IF NOT EXISTS public.background_task_queue (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    task_type TEXT NOT NULL, -- METRICS_FLUSH, RAG_PERSIST, RESEARCH_INDEX, KNOWLEDGE_ACQUIRE
    payload JSONB NOT NULL DEFAULT '{}'::jsonb,
    status TEXT NOT NULL DEFAULT 'PENDING', -- PENDING, PROCESSING, COMPLETED, FAILED
    attempts INTEGER NOT NULL DEFAULT 0,
    max_attempts INTEGER NOT NULL DEFAULT 3,
    error_message TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    processed_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_bg_tasks_status ON public.background_task_queue (status) WHERE status = 'PENDING';

-- 9. Performance Alerts
CREATE TABLE IF NOT EXISTS public.performance_alerts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    alert_type TEXT NOT NULL, -- HIGH_LATENCY, RETRIEVAL_FAILURE, MODEL_TIMEOUT, CACHE_MISS_SPIKE
    severity TEXT NOT NULL DEFAULT 'WARNING', -- WARNING, CRITICAL
    details JSONB NOT NULL DEFAULT '{}'::jsonb,
    resolved BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Row Level Security (RLS) policies
ALTER TABLE public.request_metrics ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.model_latency_metrics ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.retrieval_latency_metrics ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.response_cache ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.conversation_context_cache ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.request_routing_logs ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.streaming_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.background_task_queue ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.performance_alerts ENABLE ROW LEVEL SECURITY;

-- Allow service_role full access
DO $$
DECLARE
    t text;
BEGIN
    FOR t IN 
        SELECT tablename FROM pg_tables 
        WHERE schemaname = 'public' 
        AND tablename IN (
            'request_metrics', 'model_latency_metrics', 'retrieval_latency_metrics',
            'response_cache', 'conversation_context_cache', 'request_routing_logs',
            'streaming_events', 'background_task_queue', 'performance_alerts'
        )
    LOOP
        EXECUTE format('DROP POLICY IF EXISTS service_role_all ON public.%I', t);
        EXECUTE format('CREATE POLICY service_role_all ON public.%I FOR ALL TO service_role USING (true) WITH CHECK (true)', t);

        EXECUTE format('DROP POLICY IF EXISTS anon_select ON public.%I', t);
        EXECUTE format('CREATE POLICY anon_select ON public.%I FOR SELECT TO anon USING (true)', t);

        EXECUTE format('DROP POLICY IF EXISTS authenticated_all ON public.%I', t);
        EXECUTE format('CREATE POLICY authenticated_all ON public.%I FOR ALL TO authenticated USING (true) WITH CHECK (true)', t);
    END LOOP;
END $$;
