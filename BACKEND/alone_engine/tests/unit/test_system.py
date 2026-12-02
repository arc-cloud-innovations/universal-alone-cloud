import pytest
from app.agents import get_default_agent
from app.system.system_scanner import SystemScanner
from app.system.system_context import SystemContext, PermissionStatus


def test_system_scanner():
    agent = get_default_agent()
    scanner = SystemScanner(agent)
    ctx = scanner.scan()

    assert isinstance(ctx, SystemContext)
    assert ctx.os.name in ("macOS", "Windows", "Linux", "Darwin")
    assert ctx.cpu.cores >= 1
    assert ctx.memory.total_bytes > 0
    assert isinstance(ctx.permissions, dict)
    assert len(ctx.capabilities) > 0
