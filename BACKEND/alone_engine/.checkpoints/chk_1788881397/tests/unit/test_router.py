import pytest
from app.ai.brain import LocalFallbackProvider
from app.ai.planner import Planner
from app.core.command_router import CommandRouter
from app.tools import get_default_tool_registry
from app.system.system_context import SystemContext


def test_command_router_mappings():
    registry = get_default_tool_registry()
    provider = LocalFallbackProvider()
    planner = Planner(provider, registry)
    router = CommandRouter(planner, registry)
    dummy_ctx = SystemContext()

    # Test RAM
    plan = router.route("Check my RAM", dummy_ctx)
    assert plan.tool_name == "get_ram"

    # Test OS / System Info
    plan = router.route("What OS am I using?", dummy_ctx)
    assert plan.tool_name == "get_system_info"

    # Test Open App
    plan = router.route("Open Chrome", dummy_ctx)
    assert plan.tool_name == "open_app"
    assert plan.parameters.get("app_name") == "Chrome"

    # Test Running Apps
    plan = router.route("Show running applications", dummy_ctx)
    assert plan.tool_name == "get_running_apps"
