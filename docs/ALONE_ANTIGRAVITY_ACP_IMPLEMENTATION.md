# ALONE × Antigravity ACP Implementation (`docs/ALONE_ANTIGRAVITY_ACP_IMPLEMENTATION.md`)

- **CLI Verified:** `agy v1.5.17` (`Antigravity ACP Server 1.5.17`, `protocolVersion: 1`, `loadSession: true`, `resume/load/list/close`).
- **ACP Package:** `BACKEND/alone_engine/automation/mac_bridge/acp/` (`AcpProcessManager`, `AcpJsonRpcTransport`, `AcpSessionManager`, `AntigravityAcpClient`).
- **Bridge Integration:** `AntigravityBridge.execute_acp_conversation_stream()` + `alone_antigravity_cloud_daemon.py` (`ALONE_USE_ACP=1` default).
- **Android Unification:** `AssistantConversationProvider` (`ANTIGRAVITY_AGENT` | `ALONE_BRAIN`), `+ New Session` button, actual Antigravity response rendering, inline Approval Required card, Cancel button, and unified voice/text routing in `AloneDigitalAssistantController.kt` & `AloneNeuralCoreScreen.kt`.
