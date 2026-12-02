# Personal System Control

ALONE exposes controlled, safe system primitives mapped directly to native operating system APIs via Platform Device Agents.

## Managed Tool Domains
1. **Application Lifecycle**: `open_app`, `close_app`, `get_running_apps`, `get_installed_apps`.
2. **Hardware Telemetry**: `get_ram`, `get_cpu_usage`, `get_storage`, `get_battery_status`, `get_system_info`.
3. **Files & Projects**: `search_files`, `run_terminal`.
4. **Self-Development**: `inspect_codebase`, `execute_self_update`, `rollback_latest`.
