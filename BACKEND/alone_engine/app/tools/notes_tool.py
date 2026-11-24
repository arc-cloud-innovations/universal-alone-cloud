"""
ALONE Tool Registry - Apple Notes Control Tool
Registers note creation, checklist addition, search, reading, and tools discovery into ALONE.
"""

from typing import Dict, Any, List
from app.tools.base import Tool
from app.agents.base_agent import BaseAgent
from app.system.system_context import Capability
from app.agents.macos.notes import MacOSNotesController


class NotesControlTool(Tool):
    """Controls Apple Notes to create notes, checklists, search, and read content."""

    @property
    def name(self) -> str:
        return "notes_control"

    @property
    def description(self) -> str:
        return (
            "Creates, edits, searches, and reads Apple Notes. "
            "Supports creating notes with rich titles, checklists, appending thoughts, "
            "reading back notes with voice, and discovering Note window screen tools."
        )

    @property
    def parameters(self) -> Dict[str, Any]:
        return {
            "type": "object",
            "properties": {
                "action": {
                    "type": "string",
                    "enum": ["create", "append", "search", "read", "list", "discover_tools", "checklist"],
                    "description": "The note action to perform."
                },
                "title": {
                    "type": "string",
                    "description": "Title of the note."
                },
                "content": {
                    "type": "string",
                    "description": "Body text or paragraph to write."
                },
                "checklist": {
                    "type": "array",
                    "items": {"type": "string"},
                    "description": "List of checklist items."
                },
                "query": {
                    "type": "string",
                    "description": "Query to search within notes."
                },
                "folder": {
                    "type": "string",
                    "description": "Target folder name (default: 'Notes')."
                }
            },
            "required": ["action"]
        }

    @property
    def required_capabilities(self) -> List[str]:
        return [Capability.APPLICATION_CONTROL.value]

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        action = kwargs.get("action", "create").lower()
        title = kwargs.get("title", "") or kwargs.get("name", "")
        content = kwargs.get("content", "") or kwargs.get("text", "") or kwargs.get("body", "")
        query = kwargs.get("query", "") or content or title
        checklist = kwargs.get("checklist") or []
        folder = kwargs.get("folder", "Notes")

        if action in ["create", "new_note", "new"]:
            if not title and not content:
                title = "New Note"
            return MacOSNotesController.create_note(
                title=title or "Note",
                content=content,
                checklist=checklist,
                folder=folder
            )
        elif action in ["append", "write", "type"]:
            return MacOSNotesController.append_to_note(
                text=content or query,
                note_title=title if title else None
            )
        elif action in ["checklist", "todo"]:
            items = checklist
            if not items and content:
                items = [i.strip() for i in content.split(",") if i.strip()]
            return MacOSNotesController.create_note(
                title=title or "To-Do Checklist",
                content="",
                checklist=items,
                folder=folder
            )
        elif action in ["search", "find"]:
            return MacOSNotesController.search_notes(query=query)
        elif action in ["read", "read_latest", "speak"]:
            return MacOSNotesController.read_latest_note()
        elif action in ["list", "all"]:
            return MacOSNotesController.list_notes()
        elif action in ["discover_tools", "tools", "screen_tools"]:
            return MacOSNotesController.discover_notes_screen_tools()
        else:
            return MacOSNotesController.create_note(title=title or query, content=content, folder=folder)
