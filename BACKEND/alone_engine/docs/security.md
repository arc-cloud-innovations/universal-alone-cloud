# Security and Capability Model

## Principles
1. **No Universal/Fake Access**: ALONE strictly respects host OS sandboxes and security boundaries.
2. **Capability Gates**: Every tool declares its required capabilities (e.g. `application_control`, `terminal`, `filesystem`).
3. **Explicit Confirmation**: High-risk operations (file deletion, formatting, destructive shell scripts) trigger an interactive user confirmation modal before execution.
4. **Local Host Binding**: The local REST API server binds strictly to `127.0.0.1` by default to prevent external network exposure.
