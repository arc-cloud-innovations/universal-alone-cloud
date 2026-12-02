# ALONE Antigravity Bridge

**Publisher:** Universal Cloud Innovations Private Limited  
**Version:** 1.0.0  
**Repository:** https://github.com/arc-cloud-innovations/ALONE-Cloud-Engine  

Official Antigravity Plugin connecting **ALONE Digital AI Assistant** (Android, Vercel Cloud Orchestration, Supabase) with **Antigravity Agents** via MCP tools, ACP execution, and authorized GitHub project context.

---

## Official Installation (For Any User / System)

### Prerequisites
- **Antigravity CLI (`agy`)** installed
- **Python 3** available in `PATH` (for `mcp/server.py` and `hooks/lifecycle_hook.py`)
- **Git** available in `PATH`

### 1. Install the Extension
```bash
agy plugin install https://github.com/arc-cloud-innovations/ALONE-Cloud-Engine
```

### 2. Verify Installation
```bash
agy plugin list
```
Expected output:
- `alone-antigravity-bridge (enabled, 1.0.0)`
- Components: `1 skill, 1 agent, 1 rule, 1 MCP server, 1 hook`

*(Optional strict validation before or after installing:)*
```bash
agy plugin validate https://github.com/arc-cloud-innovations/ALONE-Cloud-Engine --strict
```

### 3. Optional Environment Configuration
By default, `mcp_config.json` connects to:
- `ALONE_ENV=production`
- `ALONE_BACKEND_URL=https://aloneengine.vercel.app`

To customize, export any of:
- `ALONE_ENV` (`development`, `staging`, or `production`)
- `ALONE_BACKEND_URL` (custom backend URL)
- `ALONE_WORKER_HMAC_SECRET` (if using HMAC-signed worker requests)

---

## Architecture

- **ALONE Android** → Submits user tasks & Yes/No approvals
- **Vercel + Supabase** → Cloud orchestration, authentication, persistent task state & conversation links
- **ALONE Antigravity Bridge** → Plugin manifest, MCP tools (`alone-bridge-mcp`), lifecycle hooks, security/permission gate, and ACP session adapter
- **Antigravity Agent** → Sole AI development agent executing authorized GitHub tasks
