# ALONE Antigravity Bridge

**Publisher:** Universal Cloud Innovations Private Limited  
**Version:** 1.0.0  

Official Antigravity Plugin connecting **ALONE Digital AI Assistant** (Android, Vercel Cloud Orchestration, Supabase) with **Antigravity Agents** via MCP tools, ACP execution, and authorized GitHub project context.

## Architecture

- **ALONE Android** → Submits user tasks & approvals
- **Vercel + Supabase** → Cloud orchestration, authentication, persistent task state & conversation links
- **ALONE Antigravity Bridge** → Plugin manifest, MCP tools (`alone-bridge-mcp`), lifecycle hooks, security/permission gate, and ACP session adapter
- **Antigravity Agent** → Sole AI development agent executing authorized GitHub tasks

## Quick Validation

```bash
agy plugin validate ./EXTENSIONS/alone-antigravity-bridge --strict
```
