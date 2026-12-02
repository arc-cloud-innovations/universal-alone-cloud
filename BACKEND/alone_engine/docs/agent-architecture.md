# Device Agent Architecture

Device Agents implement the `BaseAgent` interface to translate high-level requests into platform-specific API calls.

## BaseAgent Interface
```python
class BaseAgent(ABC):
    @property
    def platform_name(self) -> str: ...
    def get_system_context(self) -> SystemContext: ...
    def execute_tool(self, tool_name: str, params: Dict[str, Any]) -> Dict[str, Any]: ...
    def get_capabilities(self) -> Dict[str, bool]: ...
    def get_permissions(self) -> Dict[str, PermissionStatus]: ...
    def health_check(self) -> Dict[str, Any]: ...
```

## Supported Agents
- **macOS Agent** (`app/agents/macos`): Production desktop agent utilizing Darwin sysctl, system_profiler, `open -a`, AppleScript `osascript`, and psutil.
- **Windows Agent** (`app/agents/windows`): Desktop agent utilizing PowerShell, Win32 commands, and TaskKill.
- **Android Agent** (`app/agents/android`): Planned mobile companion service.
- **iOS Agent** (`app/agents/ios`): Planned mobile companion app with App Intents.
