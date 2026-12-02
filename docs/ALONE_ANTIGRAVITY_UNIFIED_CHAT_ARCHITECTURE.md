# ALONE × Antigravity — Unified Chat Architecture (`docs/ALONE_ANTIGRAVITY_UNIFIED_CHAT_ARCHITECTURE.md`)

```
┌──────────────────────────────────────────────────────────────────────┐
│                   ALONE ANDROID (Digital AI Assistant)               │
│  • Provider Toggle: [ ALONE BRAIN ] | [ ANTIGRAVITY AGENT ]          │
│  • AloneDigitalAssistantController (Voice + Text → same session)     │
│  • Normalized Chat Turns + Expandable Tool/Diff Steps + Approvals    │
└──────────────┬───────────────────────────────────────▲───────────────┘
               │ HTTPS + JWT (/v1/cloud/*)             │ Supabase + REST
               ▼                                       │
┌──────────────────────────────────────────────────────┴───────────────┐
│                 VERCEL + SUPABASE CLOUD INFRASTRUCTURE               │
│  • agent_sessions (alone_conversation_id ↔ antigravity_session_id)   │
│  • automation_tasks + automation_task_events (AloneConversationEvent)│
│  • automation_approvals + automation_artifacts                       │
└──────────────┬───────────────────────────────────────▲───────────────┘
               │ Worker Claim / Follow-up Poll         │ Sequenced Events
               ▼                                       │ & Approvals
┌──────────────────────────────────────────────────────┴───────────────┐
│             MAC AGENT DAEMON (alone_antigravity_cloud_daemon.py)     │
│  • automation/mac_bridge/acp/:                                       │
│    - AcpProcessManager (`agy acp --stdio`, stderr isolated)          │
│    - AcpJsonRpcTransport (request/response + async notifications)    │
│    - AcpSessionManager (`session/new`, `session/load`, `resume`)     │
│    - AcpPermissionHandler (maps ACP permission -> ALONE approval)    │
│    - AntigravityAcpClient + AcpEventDispatcher                       │
└──────────────┬───────────────────────────────────────▲───────────────┘
               │ JSON-RPC over stdin/stdout            │
               ▼                                       │
┌──────────────────────────────────────────────────────┴───────────────┐
│                 ANTIGRAVITY ACP SERVER (`agy v1.5.17`)               │
│  • Native agent reasoning, tools, workspace edits, diffs, approvals  │
└──────────────────────────────────────────────────────────────────────┘
```
