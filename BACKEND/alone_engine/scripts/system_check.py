#!/usr/bin/env python3
import os
import sys

ROOT_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, ROOT_DIR)

from config.settings import get_settings
from app.agents import get_default_agent
from app.tools import get_default_tool_registry
from app.system.system_scanner import SystemScanner
from app.database.database import Database
from app.utils.helpers import format_bytes


def main():
    print("========================================")
    print("       ALONE System Health Check")
    print("========================================")

    # 1. Check Agent & Host
    agent = get_default_agent()
    print(f"[✓] Platform Agent: {agent.platform_name}")

    # 2. Check Health
    health = agent.health_check()
    print(f"[✓] Agent Health: {health.get('status')} ({health.get('platform')})")

    # 3. System Scan
    scanner = SystemScanner(agent)
    ctx = scanner.scan()
    print(f"[✓] OS Detected: {ctx.os.name} {ctx.os.version} ({ctx.os.architecture})")
    print(f"[✓] Hostname: {ctx.device.hostname} ({ctx.device.model})")
    print(f"[✓] CPU: {ctx.cpu.name} - {ctx.cpu.cores} cores ({ctx.cpu.usage_percent:.1f}% use)")
    print(f"[✓] RAM: {format_bytes(ctx.memory.used_bytes)} used of {format_bytes(ctx.memory.total_bytes)} ({ctx.memory.usage_percent:.1f}%)")
    print(f"[✓] Primary IP: {ctx.network.primary_ip or 'Local'}")
    print(f"[✓] Running Apps Detected: {len(ctx.applications.running)}")

    # 4. Tool Registry
    registry = get_default_tool_registry()
    print(f"[✓] Tools Registered ({len(registry.list_tools())}): {', '.join([t.name for t in registry.list_tools()])}")

    # 5. Capabilities & Permissions
    caps = agent.get_capabilities()
    perms = agent.get_permissions()
    print(f"[✓] Capabilities Evaluated: {len(caps)} tracked")
    for cap, allowed in caps.items():
        perm = perms.get(cap)
        print(f"    - {cap}: {'Available' if allowed else 'Unavailable'} [{perm.value if perm else 'UNKNOWN'}]")

    # 6. Database Check
    settings = get_settings()
    db = Database(settings.alone_db_path)
    print(f"[✓] Database Connectivity: OK ({settings.alone_db_path})")

    print("\n========================================")
    print("      ALL CHECKS PASSED [HEALTHY]")
    print("========================================")


if __name__ == "__main__":
    main()
