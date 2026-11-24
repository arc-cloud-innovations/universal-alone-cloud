# Contributing to ALONE

Thank you for contributing to the ALONE Autonomous Multi-Device Intelligence Platform.

## Architecture Guidelines

The ALONE ecosystem consists of:

- `FRONTEND/`: Multi-platform client applications (Android, macOS, Windows, Linux) and shared UI contracts.
- `BACKEND/`:
  - `MODEL_1/`: Foundation transformer model, tokenizer, pretraining, fine-tuning, and inference engines.
  - `MODEL_2/`: Cross-platform device capability control, permission management, and action planning.
  - `MODEL_3/`: Cross-device mesh coordination, Stone Nexus protocol, and peer-to-peer transport.
  - `alone_engine/`: High-performance FastAPI backend server, module orchestration, and real-time APIs.
- `DATABASE/`: PostgreSQL schemas, Supabase migrations, and vector stores.
- `SHARED/`: Platform contracts, schemas, protocol buffers, and multi-language client SDKs.
- `INFRASTRUCTURE/`: Containerization, orchestration, IaC, and monitoring configs.

## Development Workflow

1. **Branching**: Use feature branches named `feature/<feature-name>` or `fix/<fix-name>`.
2. **Coding Standards**: Adhere to `.editorconfig` rules across Swift, Kotlin, Python, and TypeScript.
3. **Testing**: Run local test suites before submitting PRs:
   - Backend: `make test-backend`
   - Android: `make test-android`
   - macOS Agent: `make test-macos`
4. **Documentation**: Update respective subsystem `README.md` and architecture docs for any structural changes.

## Code of Conduct

Maintain professional, constructive, and respectful interactions across all project communications.

