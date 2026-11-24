# ALONE System Architecture

## 1. Grand Ecosystem Overview
The **ALONE** ecosystem is organized into modular top-level domains providing an autonomous, multi-device, cognitive intelligence system across mobile, desktop, and cloud nodes.

```
ALONE/
├── FRONTEND/                           # Pillar 1: Client Applications & Presentation
│   ├── ANDROID/                        # Android Client (app/, gradle/, releases/)
│   ├── MACOS/                          # macOS Desktop Application & Agent
│   ├── WINDOWS/                        # Windows Client & Device Agent
│   ├── LINUX/                          # Linux Client & Daemon
│   └── SHARED/                         # Cross-platform design system, assets & contracts
│
├── BACKEND/                            # Pillar 2: Core Intelligence Models & Platform Workflows
│   ├── MODEL_1/                        # Foundation Transformer, Reasoning, Pretraining & Inference
│   ├── MODEL_2/                        # Device Capabilities, Action Planning, Control & Safety
│   ├── MODEL_3/                        # Cross-Device Mesh, Stone Nexus Protocol & Agents
│   ├── alone_engine/                   # Central FastAPI backend server & master orchestration
│   ├── brain/                          # Cognitive processing pipeline
│   ├── speech/                         # Voice processing, STT, and TTS engines
│   ├── workers/                        # Background workers (GitHub, Cloud Tasks, Notifications)
│   └── gateways/                       # Gateway interfaces (API, WebSocket, Device)
│
├── DATABASE/                           # Pillar 3: Memory, Storage & Persistence
│   ├── sqlite/                         # alone.db & stone_research.db
│   ├── memory/                         # Personal memory core (vector index, decay, importance)
│   ├── storage_engine/                 # Database connectors and query repositories
│   ├── schemas/                        # Relational schema.sql and migrations
│   └── supabase/                       # Remote cloud synchronization
│
├── SHARED/                             # Common contracts, protocols, schemas, and SDKs
├── INFRASTRUCTURE/                     # Docker, Kubernetes, CI/CD, and IaC deployment
├── TESTING/                            # Test automation (unit, integration, e2e, performance)
├── SCRIPTS/                            # Build, migration, development, and release tooling
├── RELEASES/                           # Platform binary releases & deployment artifacts
└── ARCHIVE/                            # Legacy milestones, deprecated modules, and backups
```

## 2. Model Architecture
- **MODEL_1 (Foundation)**: Custom transformer foundation neural network, BPE/SentencePiece tokenizers, pretraining, supervised fine-tuning, reasoning pipelines, and streaming inference.
- **MODEL_2 (Device Control)**: Zero-trust device capability execution, action planning, risk classification, confirmation gates, and multi-platform adapters (Android, macOS, Windows, Linux).
- **MODEL_3 (Stone Nexus Mesh)**: Distributed multi-device orchestration, Ed25519 mutual authentication, end-to-end encrypted peer-to-peer communication, and cross-device task delegators.
- **alone_engine**: Production FastAPI gateway orchestrating intelligence models, real-time WebSockets, local database persistence, and client synchronization.
