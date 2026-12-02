# ALONE × Antigravity Upgrade Test Report (`docs/ALONE_ANTIGRAVITY_CHAT_TEST_REPORT.md`)

1. **Live `agy acp --stdio` Handshake & Prompt:** Passed (`Antigravity ACP Server v1.5.17`, `SESSION_READY` → `ASSISTANT_CHUNK` → `FINAL_RESPONSE`).
2. **Backend Automated Tests (`pytest`):** Executed across `test_cloud_pipeline.py`, `test_mcp_server.py`, and `test_acp_adapter.py`.
3. **Android Release Build & Device Install:** Executed `./gradlew assembleRelease --daemon` (`v1.0.81`, `versionCode 82`) and installed via ADB.
