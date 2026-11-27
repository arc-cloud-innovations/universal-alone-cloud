# ALONE — Conversation Sync Protocol (`docs/ALONE_CONVERSATION_SYNC_PROTOCOL.md`)

1. Android generates `client_message_id` and calls `POST /v1/conversations/messages`.
2. Vercel persists to `alone_chat_messages`, resolves `conversation_links`, persists to `antigravity_chat_messages`, and creates `conversation_message_deliveries` (`PENDING`) + `antigravity_agent_tasks` (`PENDING`).
3. Runtime executes turn and posts actual reply to `POST /v1/conversations/worker/responses` (HMAC-signed), which writes to `antigravity_chat_messages`, mirrors to `alone_chat_messages`, and marks delivery `DELIVERED`.
