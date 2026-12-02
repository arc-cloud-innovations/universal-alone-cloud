# ALONE System Architecture

## Overview
ALONE is a private, personal AI operating assistant modeled on Jarvis. It operates locally, prioritizes user privacy, and cleanly separates high-level cognitive orchestration (**ALONE Core**) from OS-specific execution (**Device Agents**).

```
+-------------------------------------------------------------+
|                         ALONE CORE                          |
|                                                             |
|   +-------------------+              +------------------+   |
|   |    AI Brain       |              |  Session Manager |   |
|   |  (Local/LLM)      |              | (Continuous UX)  |   |
|   +---------+---------+              +--------+---------+   |
|             |                                 |             |
|             v                                 v             |
|   +-------------------+              +------------------+   |
|   |  Command Router   | <----------> |  State Machine   |   |
|   |   & Planner       |              |  (9 States)      |   |
|   +---------+---------+              +------------------+   |
|             |                                               |
|             v                                               |
|   +-------------------+              +------------------+   |
|   | Capability Manager| -----------> | Verification     |   |
|   | & Security Policy |              | & Observer Engine|   |
|   +---------+---------+              +--------+---------+   |
|             |                                 ^             |
|             v                                 |             |
|   +-------------------------------------------+---------+   |
|   |                    Tool Registry                    |   |
+---+-------------------------+-------------------------------+---+
                              |
                     Abstract BaseAgent API
                              |
        +---------------------+---------------------+
        |                     |                     |
        v                     v                     v
+---------------+     +---------------+     +---------------+
|  macOS Agent  |     | Windows Agent |     | Android / iOS |
| (AppleScript, |     | (PowerShell / |     | (Mobile Host  |
|  sysctl, open)|     |   Win32 API)  |     |  Architecture)|
+---------------+     +---------------+     +---------------+
```

## Core Principles
1. **Core / Agent Separation**: High-level reasoning, intent classification, memory, session timeouts, and state machines are platform agnostic.
2. **Deterministic Fallbacks**: Core commands execute instantly without waiting for cloud LLMs or internet connectivity.
3. **Continuous Conversational Session**: Once activated with "Hey ALONE", the user can execute multiple commands sequentially without repeating the wake phrase.
4. **Plan-Execute-Observe-Verify**: Actions are observed before execution and verified after execution against real OS telemetry.
