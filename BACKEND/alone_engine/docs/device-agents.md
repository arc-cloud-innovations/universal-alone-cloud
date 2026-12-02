# Device Agents Specification

Device Agents implement platform-specific operations beneath the core `BaseAgent` abstraction:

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

## macOS Agent (`app/agents/macos`)
- System scanner: `sysctl`, `sw_vers`, `system_profiler`, `psutil`.
- Application launcher: `open -a` with intelligent alias resolution (e.g. Chrome -> Google Chrome, VS Code -> Visual Studio Code).
- Window events & GUI termination: `osascript` (AppleScript) and `pkill`.
- Terminal controller: sandboxed POSIX execution with timeout enforcement.
