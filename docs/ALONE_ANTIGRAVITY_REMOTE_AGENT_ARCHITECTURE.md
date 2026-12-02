# ALONE — Remote Agent & Dual-Runtime Architecture (`docs/ALONE_ANTIGRAVITY_REMOTE_AGENT_ARCHITECTURE.md`)

- **Runtime Modes:** `EXISTING_MAC_AGENT` (headless `agy acp --stdio` via `alone_antigravity_cloud_daemon.py`, verified) and `REMOTE_AGENT` (interfaced via `runtime_adapter.py`, gated on official headless/API support).
- **Gateway:** `BACKEND/alone_engine/integrations/antigravity/conversation_gateway.py` + `/v1/conversations/*` routes in `api/v1/dual_chat_routes.py`.
