-- ==============================================================================
-- ALONE x Antigravity — Dual Chat Database & Conversation Linking Schema
-- Migration: 20261147_dual_chat_and_remote_agent.sql
-- ==============================================================================

-- 1. ALONE Chat Conversations
CREATE TABLE IF NOT EXISTS public.alone_chat_conversations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    title TEXT NOT NULL DEFAULT 'New ALONE Chat',
    conversation_type TEXT NOT NULL DEFAULT 'assistant',
    provider TEXT NOT NULL DEFAULT 'alone',
    status TEXT NOT NULL DEFAULT 'ACTIVE',
    active_workspace_id TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_message_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    archived_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_alone_chat_conv_user ON public.alone_chat_conversations(user_id, last_message_at DESC);

-- 2. ALONE Chat Messages
CREATE TABLE IF NOT EXISTS public.alone_chat_messages (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id UUID NOT NULL REFERENCES public.alone_chat_conversations(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    client_message_id TEXT NOT NULL,
    role TEXT NOT NULL CHECK (role IN ('user', 'assistant', 'system')),
    content TEXT NOT NULL,
    content_type TEXT NOT NULL DEFAULT 'text',
    provider TEXT NOT NULL DEFAULT 'alone',
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    delivery_status TEXT NOT NULL DEFAULT 'DELIVERED',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, client_message_id)
);

CREATE INDEX IF NOT EXISTS idx_alone_chat_msg_conv ON public.alone_chat_messages(conversation_id, created_at ASC);

-- 3. Antigravity Chat Conversations
CREATE TABLE IF NOT EXISTS public.antigravity_chat_conversations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    title TEXT NOT NULL DEFAULT 'Antigravity Session',
    provider TEXT NOT NULL DEFAULT 'antigravity',
    runtime_mode TEXT NOT NULL DEFAULT 'EXISTING_MAC_AGENT'
        CHECK (runtime_mode IN ('REMOTE_AGENT', 'EXISTING_MAC_AGENT')),
    antigravity_session_id TEXT,
    antigravity_remote_project_id TEXT,
    workspace_id TEXT,
    status TEXT NOT NULL DEFAULT 'ACTIVE',
    last_activity_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    archived_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_agy_chat_conv_user ON public.antigravity_chat_conversations(user_id, last_activity_at DESC);

-- 4. Antigravity Chat Messages
CREATE TABLE IF NOT EXISTS public.antigravity_chat_messages (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id UUID NOT NULL REFERENCES public.antigravity_chat_conversations(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    source_message_id UUID,
    external_message_id TEXT,
    role TEXT NOT NULL CHECK (role IN ('user', 'assistant', 'tool', 'system')),
    content TEXT NOT NULL,
    content_type TEXT NOT NULL DEFAULT 'text',
    execution_status TEXT NOT NULL DEFAULT 'COMPLETED',
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_agy_chat_msg_conv ON public.antigravity_chat_messages(conversation_id, created_at ASC);

-- 5. Shared Conversation Links
CREATE TABLE IF NOT EXISTS public.conversation_links (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    alone_conversation_id UUID NOT NULL REFERENCES public.alone_chat_conversations(id) ON DELETE CASCADE,
    antigravity_conversation_id UUID NOT NULL REFERENCES public.antigravity_chat_conversations(id) ON DELETE CASCADE,
    connection_mode TEXT NOT NULL DEFAULT 'EXISTING_MAC_AGENT',
    workspace_id TEXT,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (alone_conversation_id, antigravity_conversation_id)
);

-- 6. Antigravity Agent Sessions
CREATE TABLE IF NOT EXISTS public.antigravity_agent_sessions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    antigravity_conversation_id UUID NOT NULL REFERENCES public.antigravity_chat_conversations(id) ON DELETE CASCADE,
    antigravity_session_id TEXT,
    remote_project_id TEXT,
    runtime_mode TEXT NOT NULL DEFAULT 'EXISTING_MAC_AGENT'
        CHECK (runtime_mode IN ('REMOTE_AGENT', 'EXISTING_MAC_AGENT')),
    runtime_provider TEXT NOT NULL DEFAULT 'agy-acp',
    connection_status TEXT NOT NULL DEFAULT 'DISCONNECTED',
    execution_status TEXT NOT NULL DEFAULT 'IDLE',
    last_heartbeat_at TIMESTAMPTZ,
    last_event_sequence BIGINT NOT NULL DEFAULT 0,
    started_at TIMESTAMPTZ,
    last_activity_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    ended_at TIMESTAMPTZ,
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb
);

-- 7. Conversation Message Deliveries (Outbox / Idempotency)
CREATE TABLE IF NOT EXISTS public.conversation_message_deliveries (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    source_message_id UUID NOT NULL,
    target_conversation_id UUID NOT NULL,
    delivery_provider TEXT NOT NULL DEFAULT 'EXISTING_MAC_AGENT',
    idempotency_key TEXT NOT NULL UNIQUE,
    delivery_status TEXT NOT NULL DEFAULT 'PENDING'
        CHECK (delivery_status IN ('PENDING', 'PROCESSING', 'ACCEPTED', 'DELIVERED', 'FAILED', 'RETRYING', 'CANCELLED')),
    attempt_count INTEGER NOT NULL DEFAULT 0,
    last_error TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    delivered_at TIMESTAMPTZ,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 8. Antigravity Agent Tasks & Events
CREATE TABLE IF NOT EXISTS public.antigravity_agent_tasks (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    conversation_id UUID NOT NULL REFERENCES public.antigravity_chat_conversations(id) ON DELETE CASCADE,
    session_id UUID REFERENCES public.antigravity_agent_sessions(id) ON DELETE SET NULL,
    task_type TEXT NOT NULL DEFAULT 'CHAT_TURN',
    instruction TEXT NOT NULL,
    task_status TEXT NOT NULL DEFAULT 'PENDING',
    priority INTEGER NOT NULL DEFAULT 5,
    idempotency_key TEXT NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    started_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ,
    error_message TEXT,
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb
);

CREATE TABLE IF NOT EXISTS public.antigravity_agent_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    conversation_id UUID NOT NULL REFERENCES public.antigravity_chat_conversations(id) ON DELETE CASCADE,
    session_id UUID REFERENCES public.antigravity_agent_sessions(id) ON DELETE SET NULL,
    task_id UUID REFERENCES public.antigravity_agent_tasks(id) ON DELETE CASCADE,
    event_type TEXT NOT NULL,
    sequence_number BIGINT NOT NULL,
    payload JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (session_id, sequence_number)
);

-- 9. Strict Row Level Security (User Isolation)
ALTER TABLE public.alone_chat_conversations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.alone_chat_messages ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.antigravity_chat_conversations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.antigravity_chat_messages ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.conversation_links ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.antigravity_agent_sessions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.conversation_message_deliveries ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.antigravity_agent_tasks ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.antigravity_agent_events ENABLE ROW LEVEL SECURITY;

CREATE POLICY "User owns alone_chat_conversations" ON public.alone_chat_conversations FOR ALL TO authenticated USING (auth.uid() = user_id) WITH CHECK (auth.uid() = user_id);
CREATE POLICY "User owns alone_chat_messages" ON public.alone_chat_messages FOR ALL TO authenticated USING (auth.uid() = user_id) WITH CHECK (auth.uid() = user_id);
CREATE POLICY "User owns antigravity_chat_conversations" ON public.antigravity_chat_conversations FOR ALL TO authenticated USING (auth.uid() = user_id) WITH CHECK (auth.uid() = user_id);
CREATE POLICY "User owns antigravity_chat_messages" ON public.antigravity_chat_messages FOR SELECT TO authenticated USING (auth.uid() = user_id);
CREATE POLICY "User owns conversation_links" ON public.conversation_links FOR ALL TO authenticated USING (auth.uid() = user_id) WITH CHECK (auth.uid() = user_id);
CREATE POLICY "User owns antigravity_agent_sessions" ON public.antigravity_agent_sessions FOR SELECT TO authenticated USING (auth.uid() = user_id);
CREATE POLICY "User owns conversation_message_deliveries" ON public.conversation_message_deliveries FOR SELECT TO authenticated USING (auth.uid() = user_id);
CREATE POLICY "User owns antigravity_agent_tasks" ON public.antigravity_agent_tasks FOR SELECT TO authenticated USING (auth.uid() = user_id);
CREATE POLICY "User owns antigravity_agent_events" ON public.antigravity_agent_events FOR SELECT TO authenticated USING (auth.uid() = user_id);

-- 10. Realtime Publication
DO $$
BEGIN
    BEGIN ALTER PUBLICATION supabase_realtime ADD TABLE public.alone_chat_messages; EXCEPTION WHEN duplicate_object THEN NULL; END;
    BEGIN ALTER PUBLICATION supabase_realtime ADD TABLE public.antigravity_chat_messages; EXCEPTION WHEN duplicate_object THEN NULL; END;
    BEGIN ALTER PUBLICATION supabase_realtime ADD TABLE public.antigravity_agent_events; EXCEPTION WHEN duplicate_object THEN NULL; END;
END $$;
