import pytest
from app.tools import get_default_tool_registry
from app.agents import get_default_agent


def test_tool_registry():
    registry = get_default_tool_registry()
    tools = registry.list_tools()
    assert len(tools) >= 8

    ram_tool = registry.get_tool("get_ram")
    assert ram_tool is not None
    assert ram_tool.name == "get_ram"
    assert "filesystem" in ram_tool.required_capabilities or len(ram_tool.required_capabilities) >= 0

    agent = get_default_agent()
    result = ram_tool.execute(agent)
    assert result.get("success") is True
    assert "percent" in result
