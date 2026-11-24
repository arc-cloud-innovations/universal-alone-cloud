import pytest
from app.agents import get_default_agent
from app.agents.macos.agent import MacOSAgent


def test_agent_tool_execution():
    agent = get_default_agent()
    assert agent is not None

    # Test file search tool
    res = agent.execute_tool("search_files", {"query": "README", "root_dir": "."})
    assert res.get("success") is True
    assert "files" in res

    # Test terminal execution tool
    res_term = agent.execute_tool("run_terminal", {"command": "echo 'ALONE AGENT TEST'"})
    assert res_term.get("success") is True
    assert "ALONE AGENT TEST" in res_term.get("stdout")
