# ALONE Local REST API

ALONE hosts a lightweight FastAPI REST interface for GUI, companion apps, or local clients on `http://127.0.0.1:8443`.

## Endpoints

### `GET /health`
Returns system health, platform name, and current assistant state.

### `GET /system`
Returns the serialized `SystemContext` object containing live CPU, RAM, storage, and network metrics.

### `GET /capabilities`
Returns device capability statuses and permissions.

### `GET /state`
Returns the current `AssistantState` (`IDLE`, `ACTIVE`, `LISTENING`, etc.) and session status.

### `POST /command`
Sends a natural language string command.
```json
{
  "command": "Check my RAM"
}
```

### `POST /session/start`
Explicitly initiates a continuous session.

### `POST /session/stop`
Terminates the active session and transitions ALONE to `IDLE`.
