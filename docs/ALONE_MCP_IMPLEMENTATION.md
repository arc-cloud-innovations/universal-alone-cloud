# ALONE — Remote MCP Server Implementation Plan (`docs/ALONE_MCP_IMPLEMENTATION.md`)

## Smallest Required Changes (Zero Duplication)

1. **Extend Connection Lifecycle (`supabase/migrations/20261146` + `cloud_coordinator.py`):**
   - Support all 9 connection states (`DISCONNECTED`, `CONNECTING`, `AUTHENTICATING`, `CONNECTED`, `IDLE`, `BUSY`, `RECONNECTING`, `ERROR`, `REVOKED`) in `agent_connections` without creating a second connection table.
2. **Add Remote MCP Server (`BACKEND/alone_engine/mcp_server/`):**
   - `server.py` + `router.py`: `POST /mcp` (Streamable HTTP JSON-RPC 2.0 / MCP `2025-03-26` protocol: `initialize`, `notifications/initialized`, `tools/list`, `tools/call`, `ping`).
   - `auth.py`: OAuth 2.0 Protected Resource Metadata (`/.well-known/oauth-protected-resource`), Authorization Server Metadata (`/.well-known/oauth-authorization-server`), PKCE `/oauth/authorize` + `/oauth/token` bridged to existing Supabase Auth (`auth.users`), plus scope enforcement (`alone.profile.read`, `alone.memory.read`, `alone.tasks.read`, `alone.tasks.write`, `alone.messages.write`, `alone.approvals.request`, `alone.artifacts.write`, `alone.devices.read`).
   - `tools.py`: 14 real tools delegating exclusively to existing ALONE services (`profiles`, `RAGService`, `CloudTaskOrchestrator`, `authorized_devices`, `agent_workspaces`).
3. **Mount in `BACKEND/alone_engine/api/index.py`:**
   - Mount `/mcp` and `/.well-known/*` + `/oauth/*` alongside existing `/v1/cloud/*`, `/v1/automation/*`, `/api/v1/rag/*`.
4. **Configure Antigravity IDE (`~/.gemini/config/mcp_config.json`):**
   - Add `"alone-assistant"` entry pointing to `https://aloneengine.vercel.app/mcp` without committing secrets.
5. **Automated Regression, MCP, Bidirectional & Security Tests:**
   - Extend `BACKEND/alone_engine/tests/` with `test_mcp_server.py` testing MCP protocol, OAuth/JWT scopes, all 14 tools, cross-user isolation, and bidirectional task/event unification.
