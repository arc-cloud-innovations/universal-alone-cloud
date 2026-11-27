# ALONE × Antigravity — Security & Authorization Model (`docs/ALONE_ANTIGRAVITY_SECURITY.md`)

1. **Identity & OAuth 2.0 PKCE:**
   - All `POST /mcp` calls require a verified Bearer token (`verify_supabase_jwt` + revocation check).
   - OAuth 2.0 PKCE S256 endpoints (`/.well-known/oauth-protected-resource`, `/.well-known/oauth-authorization-server`, `/oauth/register`, `/oauth/authorize`, `/oauth/token`) bind Antigravity sessions to the authenticated ALONE user without storing static secrets in `~/.gemini/config/mcp_config.json`.
2. **Scope Separation:**
   - Every MCP tool enforces a dedicated scope (`alone.profile.read`, `alone.memory.read`, `alone.tasks.read`, `alone.tasks.write`, `alone.messages.write`, `alone.approvals.request`, `alone.artifacts.write`, `alone.devices.read`).
3. **Tenant & Ownership Isolation:**
   - Every read/write tool filters by `auth_ctx["user_id"]` and verifies task ownership via `CloudTaskOrchestrator.get_task_with_catchup(task_id, user_id)` before mutating tasks, events, approvals, or artifacts.
4. **Zero Privileged Secrets on Client/IDE:**
   - `SUPABASE_SERVICE_ROLE_KEY` lives exclusively on Vercel/daemon; neither Android nor Antigravity IDE receives it.
5. **Approval Gating:**
   - Destructive operations require task-scoped user approval (`alone_request_approval` → `WAITING_FOR_APPROVAL` → Android resolution).
