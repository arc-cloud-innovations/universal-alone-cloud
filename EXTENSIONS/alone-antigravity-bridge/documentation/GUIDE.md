# ALONE Antigravity Bridge — Documentation

## 1. Installation & Validation
```bash
agy plugin validate ./EXTENSIONS/alone-antigravity-bridge --strict
agy plugin install ./EXTENSIONS/alone-antigravity-bridge
```

## 2. Configuration (`configuration/default.json`)
Supports `development`, `staging`, and `production` (`https://aloneengine.vercel.app`) via `ALONE_ENV` and `ALONE_BACKEND_URL`. Never hardcode secrets or tokens.

## 3. Authentication & Security
- HMAC-SHA256 signing (`X-Alone-Worker-Id`, `X-Alone-Timestamp`, `X-Alone-Signature`) with 300s replay protection.
- Short-lived credential rotation (`AuthenticationManager`).
- 4-tier permission enforcement (`LOW`, `MEDIUM`, `HIGH`, `CRITICAL`) requiring explicit user approval for `HIGH` and `CRITICAL` operations.
- Automatic secret redaction in logs (`redact_secrets`).

## 4. MCP Integration (`mcp/server.py`)
Exposes 8 tools over stdio JSON-RPC (`alone_get_task`, `alone_get_project_context`, `alone_get_repository_context`, `alone_get_conversation_history`, `alone_update_task_status`, `alone_publish_agent_event`, `alone_submit_execution_result`, `alone_request_user_approval`).

## 5. Known Limitations (Runtime Boundary)
- **Unattended Cloud Execution:** Vercel Serverless Functions cannot host a persistent `agy` CLI process. Unattended execution requires an active macOS/Linux host running `agy acp --stdio` or an officially supported Antigravity Remote Agent runtime.
- **MCP Scope:** MCP exposes tools and context to Antigravity; task initiation uses `agy -p` / `agy acp --stdio` via `AntigravityExecutor`.
