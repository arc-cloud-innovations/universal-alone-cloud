# MISTRAL.md — ALONE Repository Engineering Guide

This context file is automatically loaded into the ALONE Autonomous Mistral Coding & Reasoning Agent's system prompt.

## Repository Layout
- `BACKEND/alone_engine/`: FastAPI cloud engine deployed to Vercel (`https://aloneengine.vercel.app`) + local assistant server.
  - `api/index.py`: Serverless Vercel entrypoint (Mistral Bridge, Stone Chat, GitHub Auth, RAG).
  - `integrations/github/`: GitHub App Authorization Engine, UID-scoped repository sync, Supabase pgvector RAG memory.
  - `integrations/mistral/`: Trained Mistral Model Bridge (`trained_model_bridge.py`) and Cyclic Coding & Reasoning Agent (`coding_agent/`).
- `FRONTEND/ANDROID/alone/`: Jetpack Compose Android application (`com.alone`).
  - `app/src/main/java/com/alone/assistant/digital/`: ALONE Digital AI Assistant UI, STT, TTS, and Trained Mistral Bridge client.
  - `app/src/main/java/com/alone/auth/`: Supabase + GitHub OAuth sign-in & TopGitHubAuthFrame.
  - `app/src/main/java/com/alone/integrations/github/`: GitHub App Authorization API & Manager.
- `Models/`: 7 trained & aligned Mistral-family checkpoints (`ministral-3b`, `ministral-8b`, `mistral-nemo-12b`, `pixtral-12b`, `codestral-22b`, `mistral-small-24b`, `mistral-large-2`).

## Standard Verification Commands
- **Python Lint**: `BACKEND/alone_engine/.venv-coding-agent/bin/ruff check BACKEND/alone_engine/integrations/mistral`
- **Python Unit Tests**: `BACKEND/alone_engine/.venv-coding-agent/bin/pytest BACKEND/alone_engine/tests/unit/test_mistral_coding_agent.py -v`
- **Android Release Build**: `cd FRONTEND/ANDROID/alone && ./gradlew assembleRelease --daemon`
- **Backend Production Deploy**: `cd BACKEND/alone_engine && vercel --prod --yes`

## Engineering & Security Conventions
1. **Strict UID Isolation**: Never hardcode mock user accounts, tokens, or repositories belonging to another user. All Supabase queries must scope by authenticated `user_id` (UID).
2. **Surgical Edits**: Always inspect files with `get_file_outline` and `read_file_lines` before applying minimal diffs with `apply_code_diff`.
3. **Verification Gate**: Run `run_linter_and_tests` after every code modification and iterate until exit code is `0`.
4. **Zero Secrets in Client Code**: Never commit API keys, PEM private keys, or service-role secrets into Android source files or public repositories.
5. **Vercel Bundle Discipline**: Keep heavy LangGraph/MCP agent dependencies isolated in `.venv-coding-agent` rather than `api/requirements.txt` so Vercel serverless builds stay fast and compact.
