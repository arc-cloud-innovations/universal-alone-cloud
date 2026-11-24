-- ============================================================================
-- ALONE AI — Unified Neural Chain Architecture & Multi-Step Reasoning Engine
-- Migration: 20261127_alone_neural_chain_tables.sql
-- Enforces strict user UID tenancy, Row-Level Security, cascading nodes,
-- thought-chain persistence, memory linkage, and atomic execution RPCs.
-- ============================================================================

-- 1. MASTER NEURAL CHAINS TABLE
CREATE TABLE IF NOT EXISTS public.alone_neural_chains (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id TEXT NOT NULL,
    session_id TEXT,
    title TEXT NOT NULL,
    goal TEXT NOT NULL,
    root_prompt TEXT,
    model_id TEXT NOT NULL DEFAULT 'stone-neural-1',
    status TEXT NOT NULL DEFAULT 'INITIALIZING',
    current_step INT NOT NULL DEFAULT 0,
    total_steps INT NOT NULL DEFAULT 0,
    progress_percent INT NOT NULL DEFAULT 0,
    confidence_score FLOAT DEFAULT 1.0,
    context_state JSONB NOT NULL DEFAULT '{}'::jsonb,
    result_summary JSONB NOT NULL DEFAULT '{}'::jsonb,
    error_message TEXT,
    metrics JSONB NOT NULL DEFAULT '{"total_latency_ms": 0, "node_count": 0, "token_count": 0}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    completed_at TIMESTAMPTZ,
    CONSTRAINT chk_neural_chain_status CHECK (
        status IN (
            'INITIALIZING',
            'PERCEIVING',
            'REASONING',
            'PLANNING',
            'EXECUTING',
            'WAITING_APPROVAL',
            'VERIFYING',
            'COMPLETED',
            'FAILED',
            'HALTED'
        )
    )
);

-- 2. NEURAL CHAIN NODES TABLE (Step-by-step reasoning & action graph)
CREATE TABLE IF NOT EXISTS public.alone_neural_chain_nodes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    chain_id UUID NOT NULL REFERENCES public.alone_neural_chains(id) ON DELETE CASCADE,
    user_id TEXT NOT NULL,
    node_index INT NOT NULL,
    parent_node_id UUID REFERENCES public.alone_neural_chain_nodes(id) ON DELETE SET NULL,
    node_type TEXT NOT NULL,
    title TEXT NOT NULL,
    thought_chain TEXT,
    input_payload JSONB NOT NULL DEFAULT '{}'::jsonb,
    action_plan JSONB NOT NULL DEFAULT '{}'::jsonb,
    execution_result JSONB NOT NULL DEFAULT '{}'::jsonb,
    status TEXT NOT NULL DEFAULT 'PENDING',
    confidence FLOAT NOT NULL DEFAULT 1.0,
    latency_ms INT NOT NULL DEFAULT 0,
    error_message TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_neural_node_type CHECK (
        node_type IN (
            'PERCEPTION',
            'MEMORY_RECALL',
            'INTENT_DECOMPOSITION',
            'STRATEGY_SELECTION',
            'REASONING_CHAIN',
            'ACTION_EXECUTION',
            'DEVICE_NEXUS',
            'CLOUD_TASK',
            'OUTPUT_SYNTHESIS',
            'VERIFICATION'
        )
    ),
    CONSTRAINT chk_neural_node_status CHECK (
        status IN ('PENDING', 'RUNNING', 'COMPLETED', 'FAILED', 'SKIPPED')
    )
);

-- 3. NEURAL CHAIN TO USER MEMORY LINK TABLE
CREATE TABLE IF NOT EXISTS public.alone_neural_chain_memories (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    chain_id UUID NOT NULL REFERENCES public.alone_neural_chains(id) ON DELETE CASCADE,
    node_id UUID REFERENCES public.alone_neural_chain_nodes(id) ON DELETE CASCADE,
    user_id TEXT NOT NULL,
    memory_id UUID,
    relevance_score FLOAT NOT NULL DEFAULT 1.0,
    retrieval_query TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 4. NEURAL CHAIN TELEMETRY & OBSERVABILITY
CREATE TABLE IF NOT EXISTS public.alone_neural_telemetry (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    chain_id UUID NOT NULL REFERENCES public.alone_neural_chains(id) ON DELETE CASCADE,
    user_id TEXT NOT NULL,
    event_type TEXT NOT NULL,
    payload JSONB NOT NULL DEFAULT '{}'::jsonb,
    timestamp TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 5. PERFORMANCE INDEXES
CREATE INDEX IF NOT EXISTS idx_alone_neural_chains_user ON public.alone_neural_chains(user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_alone_neural_chains_status ON public.alone_neural_chains(user_id, status);
CREATE INDEX IF NOT EXISTS idx_alone_neural_nodes_chain ON public.alone_neural_chain_nodes(chain_id, node_index ASC);
CREATE INDEX IF NOT EXISTS idx_alone_neural_nodes_user ON public.alone_neural_chain_nodes(user_id);
CREATE INDEX IF NOT EXISTS idx_alone_neural_memories_chain ON public.alone_neural_chain_memories(chain_id);
CREATE INDEX IF NOT EXISTS idx_alone_neural_telemetry_chain ON public.alone_neural_telemetry(chain_id, timestamp ASC);

-- 6. ROW LEVEL SECURITY (RLS) HARDENING
ALTER TABLE public.alone_neural_chains ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.alone_neural_chains FORCE ROW LEVEL SECURITY;

ALTER TABLE public.alone_neural_chain_nodes ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.alone_neural_chain_nodes FORCE ROW LEVEL SECURITY;

ALTER TABLE public.alone_neural_chain_memories ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.alone_neural_chain_memories FORCE ROW LEVEL SECURITY;

ALTER TABLE public.alone_neural_telemetry ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.alone_neural_telemetry FORCE ROW LEVEL SECURITY;

-- Explicitly revoke access from anon
REVOKE ALL ON TABLE public.alone_neural_chains FROM anon;
REVOKE ALL ON TABLE public.alone_neural_chain_nodes FROM anon;
REVOKE ALL ON TABLE public.alone_neural_chain_memories FROM anon;
REVOKE ALL ON TABLE public.alone_neural_telemetry FROM anon;

-- Grant to authenticated and service_role
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.alone_neural_chains TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.alone_neural_chain_nodes TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.alone_neural_chain_memories TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.alone_neural_telemetry TO authenticated;

GRANT ALL ON TABLE public.alone_neural_chains TO service_role;
GRANT ALL ON TABLE public.alone_neural_chain_nodes TO service_role;
GRANT ALL ON TABLE public.alone_neural_chain_memories TO service_role;
GRANT ALL ON TABLE public.alone_neural_telemetry TO service_role;

-- Strict User Isolation Policies
DROP POLICY IF EXISTS "users_manage_own_neural_chains" ON public.alone_neural_chains;
CREATE POLICY "users_manage_own_neural_chains"
    ON public.alone_neural_chains
    FOR ALL
    TO authenticated
    USING (
        auth.uid()::text = user_id
        OR (auth.jwt() ->> 'email') = user_id
    )
    WITH CHECK (
        auth.uid()::text = user_id
        OR (auth.jwt() ->> 'email') = user_id
    );

DROP POLICY IF EXISTS "users_manage_own_neural_nodes" ON public.alone_neural_chain_nodes;
CREATE POLICY "users_manage_own_neural_nodes"
    ON public.alone_neural_chain_nodes
    FOR ALL
    TO authenticated
    USING (
        auth.uid()::text = user_id
        OR (auth.jwt() ->> 'email') = user_id
    )
    WITH CHECK (
        auth.uid()::text = user_id
        OR (auth.jwt() ->> 'email') = user_id
    );

DROP POLICY IF EXISTS "users_manage_own_neural_memories" ON public.alone_neural_chain_memories;
CREATE POLICY "users_manage_own_neural_memories"
    ON public.alone_neural_chain_memories
    FOR ALL
    TO authenticated
    USING (
        auth.uid()::text = user_id
        OR (auth.jwt() ->> 'email') = user_id
    )
    WITH CHECK (
        auth.uid()::text = user_id
        OR (auth.jwt() ->> 'email') = user_id
    );

DROP POLICY IF EXISTS "users_manage_own_neural_telemetry" ON public.alone_neural_telemetry;
CREATE POLICY "users_manage_own_neural_telemetry"
    ON public.alone_neural_telemetry
    FOR ALL
    TO authenticated
    USING (
        auth.uid()::text = user_id
        OR (auth.jwt() ->> 'email') = user_id
    )
    WITH CHECK (
        auth.uid()::text = user_id
        OR (auth.jwt() ->> 'email') = user_id
    );

-- 7. ATOMIC STORED PROCEDURES & RPCS

-- 7A. RPC to create a new neural chain
CREATE OR REPLACE FUNCTION public.rpc_create_neural_chain(
    p_user_id TEXT,
    p_title TEXT,
    p_goal TEXT,
    p_root_prompt TEXT DEFAULT NULL,
    p_session_id TEXT DEFAULT NULL,
    p_model_id TEXT DEFAULT 'stone-neural-1',
    p_context_state JSONB DEFAULT '{}'::jsonb
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    v_chain_id UUID;
    v_result JSONB;
BEGIN
    -- Verify authorized caller if called by authenticated role
    IF auth.role() = 'authenticated' AND auth.uid()::text <> p_user_id AND (auth.jwt() ->> 'email') <> p_user_id THEN
        RAISE EXCEPTION 'Access Denied: Cannot create neural chain for another user.';
    END IF;

    INSERT INTO public.alone_neural_chains (
        user_id, session_id, title, goal, root_prompt, model_id, status, context_state
    ) VALUES (
        p_user_id, p_session_id, p_title, p_goal, p_root_prompt, p_model_id, 'INITIALIZING', p_context_state
    )
    RETURNING id INTO v_chain_id;

    -- Telemetry record
    INSERT INTO public.alone_neural_telemetry (chain_id, user_id, event_type, payload)
    VALUES (v_chain_id, p_user_id, 'CHAIN_CREATED', jsonb_build_object('title', p_title, 'goal', p_goal));

    SELECT jsonb_build_object(
        'status', 'success',
        'chain_id', v_chain_id,
        'user_id', p_user_id,
        'created_at', NOW()
    ) INTO v_result;

    RETURN v_result;
END;
$$;

-- 7B. RPC to append a thought / action node to a neural chain
CREATE OR REPLACE FUNCTION public.rpc_append_neural_node(
    p_chain_id UUID,
    p_user_id TEXT,
    p_node_type TEXT,
    p_title TEXT,
    p_thought_chain TEXT DEFAULT NULL,
    p_parent_node_id UUID DEFAULT NULL,
    p_input_payload JSONB DEFAULT '{}'::jsonb,
    p_action_plan JSONB DEFAULT '{}'::jsonb
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    v_node_id UUID;
    v_node_idx INT;
    v_result JSONB;
BEGIN
    IF auth.role() = 'authenticated' AND auth.uid()::text <> p_user_id AND (auth.jwt() ->> 'email') <> p_user_id THEN
        RAISE EXCEPTION 'Access Denied: Node user_id mismatch.';
    END IF;

    -- Calculate next node index
    SELECT COALESCE(MAX(node_index), 0) + 1 INTO v_node_idx
    FROM public.alone_neural_chain_nodes
    WHERE chain_id = p_chain_id;

    INSERT INTO public.alone_neural_chain_nodes (
        chain_id, user_id, node_index, parent_node_id, node_type, title,
        thought_chain, input_payload, action_plan, status
    ) VALUES (
        p_chain_id, p_user_id, v_node_idx, p_parent_node_id, p_node_type, p_title,
        p_thought_chain, p_input_payload, p_action_plan, 'RUNNING'
    )
    RETURNING id INTO v_node_id;

    -- Update chain stats
    UPDATE public.alone_neural_chains
    SET current_step = v_node_idx,
        total_steps = GREATEST(total_steps, v_node_idx),
        status = CASE 
            WHEN p_node_type = 'REASONING_CHAIN' THEN 'REASONING'
            WHEN p_node_type = 'ACTION_EXECUTION' THEN 'EXECUTING'
            WHEN p_node_type = 'VERIFICATION' THEN 'VERIFYING'
            ELSE status
        END,
        updated_at = NOW()
    WHERE id = p_chain_id AND user_id = p_user_id;

    INSERT INTO public.alone_neural_telemetry (chain_id, user_id, event_type, payload)
    VALUES (p_chain_id, p_user_id, 'NODE_STARTED', jsonb_build_object('node_id', v_node_id, 'node_index', v_node_idx, 'node_type', p_node_type, 'title', p_title));

    SELECT jsonb_build_object(
        'status', 'success',
        'node_id', v_node_id,
        'chain_id', p_chain_id,
        'node_index', v_node_idx
    ) INTO v_result;

    RETURN v_result;
END;
$$;

-- 7C. RPC to update a node's status and execution result
CREATE OR REPLACE FUNCTION public.rpc_update_neural_node(
    p_node_id UUID,
    p_user_id TEXT,
    p_status TEXT,
    p_thought_chain TEXT DEFAULT NULL,
    p_execution_result JSONB DEFAULT '{}'::jsonb,
    p_confidence FLOAT DEFAULT 1.0,
    p_latency_ms INT DEFAULT 0,
    p_error_message TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    v_chain_id UUID;
    v_result JSONB;
BEGIN
    IF auth.role() = 'authenticated' AND auth.uid()::text <> p_user_id AND (auth.jwt() ->> 'email') <> p_user_id THEN
        RAISE EXCEPTION 'Access Denied: Node user_id mismatch.';
    END IF;

    UPDATE public.alone_neural_chain_nodes
    SET status = p_status,
        thought_chain = COALESCE(p_thought_chain, thought_chain),
        execution_result = COALESCE(p_execution_result, execution_result),
        confidence = p_confidence,
        latency_ms = p_latency_ms,
        error_message = p_error_message,
        updated_at = NOW()
    WHERE id = p_node_id AND user_id = p_user_id
    RETURNING chain_id INTO v_chain_id;

    IF v_chain_id IS NOT NULL THEN
        -- Telemetry
        INSERT INTO public.alone_neural_telemetry (chain_id, user_id, event_type, payload)
        VALUES (v_chain_id, p_user_id, 'NODE_UPDATED', jsonb_build_object('node_id', p_node_id, 'status', p_status, 'confidence', p_confidence, 'latency_ms', p_latency_ms));
    END IF;

    SELECT jsonb_build_object(
        'status', 'success',
        'node_id', p_node_id,
        'chain_id', v_chain_id,
        'node_status', p_status
    ) INTO v_result;

    RETURN v_result;
END;
$$;

-- 7D. RPC to finalize a neural chain
CREATE OR REPLACE FUNCTION public.rpc_finalize_neural_chain(
    p_chain_id UUID,
    p_user_id TEXT,
    p_status TEXT,
    p_result_summary JSONB DEFAULT '{}'::jsonb,
    p_metrics JSONB DEFAULT '{}'::jsonb,
    p_error_message TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    v_result JSONB;
BEGIN
    IF auth.role() = 'authenticated' AND auth.uid()::text <> p_user_id AND (auth.jwt() ->> 'email') <> p_user_id THEN
        RAISE EXCEPTION 'Access Denied: Chain user_id mismatch.';
    END IF;

    UPDATE public.alone_neural_chains
    SET status = p_status,
        result_summary = p_result_summary,
        metrics = p_metrics,
        error_message = p_error_message,
        progress_percent = CASE WHEN p_status = 'COMPLETED' THEN 100 ELSE progress_percent END,
        completed_at = CASE WHEN p_status IN ('COMPLETED', 'FAILED', 'HALTED') THEN NOW() ELSE completed_at END,
        updated_at = NOW()
    WHERE id = p_chain_id AND user_id = p_user_id;

    INSERT INTO public.alone_neural_telemetry (chain_id, user_id, event_type, payload)
    VALUES (p_chain_id, p_user_id, 'CHAIN_FINALIZED', jsonb_build_object('status', p_status, 'metrics', p_metrics));

    SELECT jsonb_build_object(
        'status', 'success',
        'chain_id', p_chain_id,
        'final_status', p_status,
        'completed_at', NOW()
    ) INTO v_result;

    RETURN v_result;
END;
$$;

-- 7E. RPC to fetch all neural chains for a user
CREATE OR REPLACE FUNCTION public.rpc_get_user_neural_chains(
    p_user_id TEXT,
    p_limit INT DEFAULT 20,
    p_status TEXT DEFAULT NULL
)
RETURNS TABLE (
    id UUID,
    title TEXT,
    goal TEXT,
    status TEXT,
    current_step INT,
    total_steps INT,
    progress_percent INT,
    confidence_score FLOAT,
    created_at TIMESTAMPTZ,
    updated_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ
)
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
BEGIN
    IF auth.role() = 'authenticated' AND auth.uid()::text <> p_user_id AND (auth.jwt() ->> 'email') <> p_user_id THEN
        RAISE EXCEPTION 'Access Denied: Cannot view other users neural chains.';
    END IF;

    RETURN QUERY
    SELECT 
        c.id, c.title, c.goal, c.status, c.current_step, c.total_steps,
        c.progress_percent, c.confidence_score, c.created_at, c.updated_at, c.completed_at
    FROM public.alone_neural_chains c
    WHERE c.user_id = p_user_id
      AND (p_status IS NULL OR c.status = p_status)
    ORDER BY c.created_at DESC
    LIMIT p_limit;
END;
$$;

-- 7F. RPC to retrieve full neural chain tree with all nodes
CREATE OR REPLACE FUNCTION public.rpc_get_full_neural_chain(
    p_chain_id UUID,
    p_user_id TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    v_chain JSONB;
    v_nodes JSONB;
    v_result JSONB;
BEGIN
    IF auth.role() = 'authenticated' AND auth.uid()::text <> p_user_id AND (auth.jwt() ->> 'email') <> p_user_id THEN
        RAISE EXCEPTION 'Access Denied: Chain user_id mismatch.';
    END IF;

    SELECT to_jsonb(c) INTO v_chain
    FROM public.alone_neural_chains c
    WHERE c.id = p_chain_id AND c.user_id = p_user_id;

    IF v_chain IS NULL THEN
        RETURN jsonb_build_object('status', 'error', 'message', 'Neural chain not found or access denied');
    END IF;

    SELECT COALESCE(jsonb_agg(to_jsonb(n) ORDER BY n.node_index ASC), '[]'::jsonb) INTO v_nodes
    FROM public.alone_neural_chain_nodes n
    WHERE n.chain_id = p_chain_id AND n.user_id = p_user_id;

    SELECT jsonb_build_object(
        'status', 'success',
        'chain', v_chain,
        'nodes', v_nodes
    ) INTO v_result;

    RETURN v_result;
END;
$$;

-- Grant EXECUTE on RPCs
GRANT EXECUTE ON FUNCTION public.rpc_create_neural_chain TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.rpc_append_neural_node TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.rpc_update_neural_node TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.rpc_finalize_neural_chain TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.rpc_get_user_neural_chains TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.rpc_get_full_neural_chain TO authenticated, service_role;
