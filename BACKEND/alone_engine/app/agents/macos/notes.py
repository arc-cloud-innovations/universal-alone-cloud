"""
ALONE Platform Subsystem - macOS Apple Notes Agent & Controller
Provides high-speed native and UI control for Apple Notes:
- Creating notes with rich HTML titles, paragraphs, checklists, and tables
- Appending content and thoughts to active notes
- Searching, reading, and listing notes
- Discovering Notes window screen tools and mapping natural voice commands
"""

import subprocess
import html
from typing import Dict, Any, List, Optional
from app.utils.logger import get_logger

logger = get_logger("agents.macos.notes")


class MacOSNotesController:
    """Controls Apple Notes on macOS via native AppleScript and GUI integration."""

    @classmethod
    def create_note(
        cls,
        title: str,
        content: str = "",
        checklist: Optional[List[str]] = None,
        folder: str = "Notes"
    ) -> Dict[str, Any]:
        """Creates a new note in Apple Notes with rich HTML formatting and displays it."""
        clean_title = title.strip() or "Untitled Note"
        clean_content = content.strip()

        # Build clean HTML note body
        body_parts = [f"<h1>{html.escape(clean_title)}</h1>"]
        if clean_content:
            for line in clean_content.split("\n"):
                if line.strip():
                    body_parts.append(f"<p>{html.escape(line.strip())}</p>")

        if checklist:
            body_parts.append("<br>")
            body_parts.append("<ul>")
            for item in checklist:
                clean_item = item.strip()
                if clean_item:
                    body_parts.append(f'<li><input type="checkbox"> {html.escape(clean_item)}</li>')
            body_parts.append("</ul>")

        html_body = "".join(body_parts)
        # Escape for AppleScript string
        escaped_title = clean_title.replace('"', '\\"')
        escaped_body = html_body.replace('"', '\\"')
        escaped_folder = folder.replace('"', '\\"')

        script = f'''
tell application "Notes"
    activate
    tell default account
        try
            set targetFolder to folder "{escaped_folder}"
        on error
            set targetFolder to folder 1
        end try
        set newNote to make new note at targetFolder with properties {{name:"{escaped_title}", body:"{escaped_body}"}}
        show newNote
        return id of newNote
    end tell
end tell
'''
        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=8)
            if res.returncode == 0:
                note_id = res.stdout.strip()
                msg = f"Created new note '{clean_title}' in Apple Notes."
                logger.info(f"{msg} (ID: {note_id})")
                return {
                    "success": True,
                    "message": msg,
                    "note_id": note_id,
                    "title": clean_title,
                    "folder": folder
                }
            else:
                logger.warning(f"AppleScript note creation warning: {res.stderr}")
                return {"success": False, "message": f"Could not create note: {res.stderr.strip()}"}
        except Exception as e:
            logger.error(f"Error creating note in Apple Notes: {e}", exc_info=True)
            return {"success": False, "message": f"Note creation error: {str(e)}"}

    @classmethod
    def append_to_note(cls, text: str, note_title: Optional[str] = None) -> Dict[str, Any]:
        """Appends text or a paragraph to an existing note."""
        clean_text = text.strip()
        escaped_text = html.escape(clean_text).replace('"', '\\"')

        if note_title:
            escaped_target = note_title.replace('"', '\\"')
            script = f'''
tell application "Notes"
    activate
    tell default account
        set theNote to first note whose name contains "{escaped_target}"
        set body of theNote to (body of theNote & "<p>{escaped_text}</p>")
        show theNote
        return name of theNote
    end tell
end tell
'''
        else:
            # Append to currently active / most recently modified note
            script = f'''
tell application "Notes"
    activate
    tell default account
        set theNote to note 1
        set body of theNote to (body of theNote & "<p>{escaped_text}</p>")
        show theNote
        return name of theNote
    end tell
end tell
'''
        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=6)
            if res.returncode == 0:
                note_name = res.stdout.strip()
                return {
                    "success": True,
                    "message": f"Appended text to note '{note_name}'.",
                    "note_name": note_name,
                    "appended": clean_text
                }
            return {"success": False, "message": f"Could not append to note: {res.stderr.strip()}"}
        except Exception as e:
            return {"success": False, "message": f"Append error: {str(e)}"}

    @classmethod
    def search_notes(cls, query: str) -> Dict[str, Any]:
        """Searches notes matching a query string."""
        clean_query = query.strip()
        escaped = clean_query.replace('"', '\\"')

        script = f'''
tell application "Notes"
    activate
    set matchedNotes to {{}}
    tell default account
        repeat with aNote in (every note)
            if (name of aNote contains "{escaped}") or (plaintext of aNote contains "{escaped}") then
                set end of matchedNotes to (name of aNote & "||" & id of aNote)
            end if
        end repeat
    end tell
    return matchedNotes
end tell
'''
        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=8)
            if res.returncode == 0:
                raw_matches = res.stdout.strip()
                results = []
                if raw_matches:
                    for item in raw_matches.split(", "):
                        if "||" in item:
                            n_title, n_id = item.split("||", 1)
                            results.append({"title": n_title.strip(), "id": n_id.strip()})
                if results:
                    return {
                        "success": True,
                        "message": f"Found {len(results)} notes matching '{clean_query}'.",
                        "notes": results
                    }
                return {"success": True, "message": f"No notes found matching '{clean_query}'.", "notes": []}
            return {"success": False, "message": res.stderr.strip(), "notes": []}
        except Exception as e:
            return {"success": False, "message": str(e), "notes": []}

    @classmethod
    def list_notes(cls, limit: int = 10) -> Dict[str, Any]:
        """Lists recent notes from Apple Notes."""
        script = f'''
tell application "Notes"
    set noteList to {{}}
    tell default account
        set allNotes to notes
        set n_count to count of allNotes
        if n_count > {limit} then set n_count to {limit}
        repeat with i from 1 to n_count
            set n to item i of allNotes
            set end of noteList to (name of n & "||" & id of n)
        end repeat
    end tell
    return noteList
end tell
'''
        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=6)
            if res.returncode == 0:
                raw = res.stdout.strip()
                notes = []
                if raw:
                    for item in raw.split(", "):
                        if "||" in item:
                            t, i = item.split("||", 1)
                            notes.append({"title": t.strip(), "id": i.strip()})
                return {"success": True, "notes": notes, "count": len(notes)}
            return {"success": False, "message": res.stderr.strip(), "notes": []}
        except Exception as e:
            return {"success": False, "message": str(e), "notes": []}

    @classmethod
    def read_latest_note(cls) -> Dict[str, Any]:
        """Reads plaintext content of the active / latest note for speech synthesis."""
        script = '''
tell application "Notes"
    activate
    tell default account
        set theNote to note 1
        set noteName to name of theNote
        set noteText to plaintext of theNote
        return noteName & "||" & noteText
    end tell
end tell
'''
        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=6)
            if res.returncode == 0 and "||" in res.stdout:
                title, content = res.stdout.strip().split("||", 1)
                return {
                    "success": True,
                    "title": title.strip(),
                    "content": content.strip()[:1000],
                    "message": f"Note '{title.strip()}': {content.strip()[:300]}"
                }
            return {"success": False, "message": "Could not read active note."}
        except Exception as e:
            return {"success": False, "message": str(e)}

    @classmethod
    def discover_notes_screen_tools(cls) -> Dict[str, Any]:
        """
        Discovers all tools on the Note window screen (green frame) and maps natural commands:
        - New Note / Compose
        - Search Field
        - Checklist Tool
        - Table Tool
        - Text Formatting (Aa)
        - Folder Navigation
        - Note Canvas Editor
        """
        tools = [
            {
                "id": "tool_new_note",
                "name": "Compose / New Note",
                "icon": "📝",
                "action": "new_note",
                "description": "Creates a fresh blank note canvas",
                "command_examples": [
                    "Create a new note",
                    "Take a note",
                    "New note titled Project Ideas"
                ]
            },
            {
                "id": "tool_checklist",
                "name": "Checklist Tool",
                "icon": "🔘",
                "action": "checklist",
                "description": "Inserts interactive checkmark items",
                "command_examples": [
                    "Add checklist: Groceries, Milk, Bread",
                    "Create a to-do list in note",
                    "Add checklist item"
                ]
            },
            {
                "id": "tool_table",
                "name": "Table Tool",
                "icon": "📊",
                "action": "table",
                "description": "Inserts structured grid table in the note",
                "command_examples": [
                    "Insert table into note",
                    "Create a 3 column table",
                    "Add table for task status"
                ]
            },
            {
                "id": "tool_format",
                "name": "Text Format (Aa)",
                "icon": "🔤",
                "action": "format",
                "description": "Styles Title, Heading, Subheading, Bold, Monospace",
                "command_examples": [
                    "Format first line as Title",
                    "Make text bold",
                    "Format as Heading"
                ]
            },
            {
                "id": "tool_search",
                "name": "Search Field",
                "icon": "🔍",
                "action": "search",
                "description": "Searches notes across All iCloud and local folders",
                "command_examples": [
                    "Search notes for access key",
                    "Find note about Flutter",
                    "Search notes for passwords"
                ]
            },
            {
                "id": "tool_folders",
                "name": "Folder Sidebar",
                "icon": "📁",
                "action": "folder",
                "description": "Switches between iCloud, Notes, and custom folders",
                "command_examples": [
                    "Show folder All iCloud",
                    "Switch to folder pages",
                    "Show notes list"
                ]
            },
            {
                "id": "tool_editor",
                "name": "Canvas Editor",
                "icon": "✍️",
                "action": "type",
                "description": "Types thoughts, paragraphs, and dictated voice content",
                "command_examples": [
                    "Write note: Follow up with Sanjay at 5 PM",
                    "Append to note: Discussion concluded successfully",
                    "Read my latest note"
                ]
            }
        ]

        return {
            "success": True,
            "application": "Apple Notes",
            "window": "All iCloud",
            "tools_count": len(tools),
            "tools": tools,
            "natural_commands_summary": [
                "Create a note titled <title> with <content>",
                "Take a note: <content>",
                "Add checklist: <item 1>, <item 2>",
                "Search notes for <query>",
                "Read my latest note",
                "Append to note: <text>"
            ]
        }
