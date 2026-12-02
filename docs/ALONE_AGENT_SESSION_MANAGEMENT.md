# ALONE — Agent Session Management (`docs/ALONE_AGENT_SESSION_MANAGEMENT.md`)

- `antigravity_agent_sessions` tracks `antigravity_conversation_id`, `antigravity_session_id` (ACP session), `runtime_mode` (`EXISTING_MAC_AGENT` | `REMOTE_AGENT`), `connection_status`, `execution_status`, `last_event_sequence`, and `last_activity_at`.
- `AcpSessionManager` binds `alone_conversation_id` ↔ `antigravity_session_id` and reuses `session/load` across follow-up messages.
