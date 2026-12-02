# ALONE — Chat Security & RLS (`docs/ALONE_CHAT_SECURITY_AND_RLS.md`)

- All 9 tables in `20261147_dual_chat_and_remote_agent.sql` enable RLS with `auth.uid() = user_id` isolation.
- Cross-user conversation reads/writes return `403 Forbidden` in `DualChatConversationGateway`.
- `SUPABASE_SERVICE_ROLE_KEY` and `ALONE_WORKER_HMAC_SECRET` never leave trusted backend/worker infrastructure.
