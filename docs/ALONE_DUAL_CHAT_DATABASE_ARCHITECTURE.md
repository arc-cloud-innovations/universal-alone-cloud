# ALONE — Dual Chat Database Architecture (`docs/ALONE_DUAL_CHAT_DATABASE_ARCHITECTURE.md`)

## Two Independent Chat Domains + Shared Linking & Delivery Layer

1. **ALONE Chat Domain:**
   - `public.alone_chat_conversations`
   - `public.alone_chat_messages`
2. **Antigravity Chat Domain:**
   - `public.antigravity_chat_conversations`
   - `public.antigravity_chat_messages`
3. **Shared Coordination & Delivery Domain:**
   - `public.conversation_links` (`alone_conversation_id` ↔ `antigravity_conversation_id`)
   - `public.antigravity_agent_sessions` (`REMOTE_AGENT` | `EXISTING_MAC_AGENT`)
   - `public.conversation_message_deliveries` (`PENDING` → `PROCESSING` → `ACCEPTED` → `DELIVERED` / `FAILED` / `RETRYING` / `CANCELLED`, unique `idempotency_key`)
   - `public.antigravity_agent_tasks`
   - `public.antigravity_agent_events` (`UNIQUE(session_id, sequence_number)`)

All tables enforce strict RLS (`auth.uid() = user_id`), with `service_role` reserved exclusively for Vercel & the persistent daemon.
