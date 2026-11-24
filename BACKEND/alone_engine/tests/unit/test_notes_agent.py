"""
Unit tests for ALONE Apple Notes Agent & Screen Control Tool
Verifies note creation, checklist addition, search, tools discovery, and intent parsing.
"""

import pytest
from app.agents.macos.notes import MacOSNotesController
from app.tools.notes_tool import NotesControlTool
from app.agents.macos.agent import MacOSAgent
from app.ai.intent import RuleBasedIntentDetector


def test_notes_tools_discovery():
    """Verifies that Notes screen tools (Green Frame) are discovered with natural commands."""
    res = MacOSNotesController.discover_notes_screen_tools()
    assert res["success"] is True
    assert res["tools_count"] >= 6
    tool_names = [t["name"] for t in res["tools"]]
    assert any("New Note" in n for n in tool_names)
    assert any("Checklist" in n for n in tool_names)
    assert any("Table" in n for n in tool_names)
    assert any("Search" in n for n in tool_names)
    assert len(res["natural_commands_summary"]) >= 4


def test_notes_intent_detection():
    """Verifies that user natural speech commands route to notes_control tool."""
    # 1. Create note titled X with Y
    r1 = RuleBasedIntentDetector.detect("create note titled Shopping List with Milk, Bread, and Coffee")
    assert r1 is not None
    assert r1.tool_name == "notes_control"
    assert r1.parameters.get("action") == "create"
    assert "Shopping List" in r1.parameters.get("title", "")

    # 2. Add checklist
    r2 = RuleBasedIntentDetector.detect("add checklist to note: buy groceries, finish code, review PR")
    assert r2 is not None
    assert r2.tool_name == "notes_control"
    assert r2.parameters.get("action") == "checklist"

    # 3. Take a note
    r3 = RuleBasedIntentDetector.detect("take a note meeting scheduled at 5pm with Sanjay")
    assert r3 is not None
    assert r3.tool_name == "notes_control"
    assert r3.parameters.get("action") == "create"

    # 4. Read note
    r4 = RuleBasedIntentDetector.detect("read my latest note")
    assert r4 is not None
    assert r4.tool_name == "notes_control"
    assert r4.parameters.get("action") == "read"

    # 5. Discover note tools
    r5 = RuleBasedIntentDetector.detect("what are the notes tools")
    assert r5 is not None
    assert r5.tool_name == "notes_control"
    assert r5.parameters.get("action") == "discover_tools"


def test_notes_control_tool_execution():
    """Verifies tool wrapper execution."""
    agent = MacOSAgent()
    tool = NotesControlTool()

    # Discover tools
    disc = tool.execute(agent, action="discover_tools")
    assert disc["success"] is True
    assert "tools" in disc

    # Search notes
    search_res = tool.execute(agent, action="search", query="nonexistent_random_key_12345")
    assert search_res["success"] is True
    assert isinstance(search_res["notes"], list)
