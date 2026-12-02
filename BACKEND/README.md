# ALONE Backend Architecture — Intelligence, Control & Mesh Models

## 1. Overview
The `BACKEND/` directory encapsulates the computational core, AI models, platform device workflows, and API engines of the ALONE ecosystem. It houses the three primary intelligence models alongside the central engine server, background workers, and gateway adapters.

---

## 2. Model Pillars

```
ALONE/BACKEND/
├── README.md               # Master backend architecture specification
│
├── MODEL_1/                # Cognitive Intelligence & Foundation Neural Model
│   ├── configs/            # Foundation & training hyperparameters
│   ├── foundation/         # Attention, embeddings, transformer, dense FFN, MoE, RMSNorm
│   ├── intelligence/       # Conversation & reasoning intelligence pipelines
│   ├── tokenizer/          # BPE, SentencePiece, Unigram, vocabulary & tokenizer eval
│   ├── datasets/           # Conversation, reasoning, code, math, multilingual data
│   ├── training/           # Pretraining, SFT, DPO, distributed training, checkpoints
│   ├── inference/          # KV cache, batching, streaming, loader, model server
│   ├── evaluation/         # Benchmarks, foundation, safety, reasoning test suites
│   ├── experiments/        # Research experiments & ablation logs
│   ├── infrastructure/     # Compute cluster orchestration & GPU profiles
│   ├── documentation/      # Mathematical and algorithmic specifications
│   └── tests/              # Architecture unit & integration tests
│
├── MODEL_2/                # Physical Device Action & System Control
│   ├── control_engine/     # Unified cross-platform control engine
│   ├── device_capabilities/# Hardware capability registry and contracts
│   ├── action_planning/    # Step decomposition and command interpretation
│   ├── permission_manager/ # Zero-trust security policy checks
│   ├── platform_adapters/  # Native platform adapters (Android, macOS, Windows, Linux)
│   ├── safety/             # Risk classification and human confirmation gate
│   ├── verification/       # State observation and post-action verification
│   ├── versions/           # Control versions v1 through v5
│   └── tests/              # Verification test suite
│
├── MODEL_3/                # Cross-Device Mesh & Distributed Orchestration (Stone Nexus)
│   ├── stone_nexus/        # Mesh core, task planning, state, memory, and recovery
│   ├── agents/             # Platform agent nodes (macOS, Android, Windows, Linux, shared)
│   ├── protocol/           # JSON schemas for pairing, identity, and messages (stone-nexus-v1)
│   ├── transport/          # Peer-to-peer transport & encrypted channels
│   ├── routing/            # Capability & request mesh routing
│   ├── integrations/       # Remote integrations and adapters
│   ├── security/           # Ed25519 crypto keys & mutual auth
│   ├── tests/              # Mesh integration tests
│   └── docs/               # Protocol and network documentation
│
├── alone_engine/           # Central FastAPI backend server & master router
├── brain/                  # Cognitive processing pipeline
├── speech/                 # Voice processing, STT, and TTS engines
├── workers/                # Background async workers
└── gateways/               # API, WebSocket, and Device gateways
```
