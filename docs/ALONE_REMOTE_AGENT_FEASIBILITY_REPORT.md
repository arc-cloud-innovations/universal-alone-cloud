# ALONE — Antigravity Remote Agent Feasibility Report (`docs/ALONE_REMOTE_AGENT_FEASIBILITY_REPORT.md`)

**Date:** 2026-11-25  
**CLI Tested:** `agy 1.5.17`

---

## 1. Direct Test Results

1. **`agy --remote-agent` Headless Probe:**
   - Command: `agy --remote-agent --print "Reply with exactly: REMOTE_OK" --output-format stream-json`
   - Actual Output: `error: --remote-agent does not support --print yet`
2. **Vercel Serverless Compatibility:**
   - Google does **not** publish an official public server-to-server REST API for creating/messaging Antigravity Remote Agent sessions from a third-party Vercel backend.
   - Per project security rules, we **will not** reverse-engineer private endpoints, scrape browser sessions, or reuse personal login cookies.

---

## 2. Supported Integration Boundary

| Runtime Mode | Supported Headlessly (No IDE GUI)? | How It Runs |
|---|---|---|
| **`EXISTING_MAC_AGENT` (`agy acp --stdio`)** | **Yes (Verified)** | Persistent daemon (`alone_antigravity_cloud_daemon.py`) on macOS (or any authenticated headless Linux/macOS host) communicating via JSON-RPC stdio without opening the IDE GUI. |
| **`REMOTE_AGENT` (`agy --remote-agent`)** | **Not yet supported for headless/API dispatch** | `agy 1.5.17` rejects `--print` with `--remote-agent`, and no public server-to-server API exists. |

**Recommendation:** Implement the full **Dual Chat Database (`alone_chat_*` + `antigravity_chat_*` + `conversation_links`)**, **ALONE Conversation Gateway** on Vercel, and **Runtime Adapter** supporting both `EXISTING_MAC_AGENT` (active & verified) and `REMOTE_AGENT` (cleanly surfaced as `REMOTE_AGENT_UNSUPPORTED_HEADLESS` until Google exposes a supported headless/API interface).
