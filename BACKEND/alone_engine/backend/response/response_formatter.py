"""Response Formatter for ALONE.
Formats cloud task outcomes, verification evidence, and GitHub changes
into readable chat cards, markdown summaries, and speech-ready text.
"""

from typing import Dict, Any, List, Optional


class ResponseFormatter:
    """Formats raw execution traces into clean assistant responses."""

    @staticmethod
    def format_chat_card(result_data: Dict[str, Any]) -> str:
        """Produces a clean markdown summary for ALONE chat."""
        status = result_data.get("status", "COMPLETED")
        repo = result_data.get("repositories_affected", ["repo"])[0] if result_data.get("repositories_affected") else "Repository"
        summary = result_data.get("user_summary", "")

        status_badge = "✅ COMPLETED & VERIFIED" if status == "COMPLETED" else f"⚠️ {status}"

        card = f"### {status_badge}\n"
        card += f"**Repository**: `{repo}`\n\n"
        card += f"{summary}\n"

        actions = result_data.get("actions_performed", [])
        if actions:
            card += "\n**Actions Performed**:\n"
            for act in actions:
                card += f"- {act}\n"

        files = result_data.get("files_affected", [])
        if files:
            card += "\n**Files Affected**:\n"
            for f in files:
                card += f"- `{f}`\n"

        links = result_data.get("github_links", [])
        if links:
            card += "\n**Links**:\n"
            for l in links:
                card += f"- [{l.get('title', 'View on GitHub')}]({l.get('url', '#')})\n"

        return card

    @staticmethod
    def format_voice_script(result_data: Dict[str, Any]) -> str:
        """Produces concise text for ALONE TTS."""
        voice = result_data.get("voice_response")
        if voice:
            return voice

        status = result_data.get("status", "COMPLETED")
        repos = result_data.get("repositories_affected", [])
        repo_name = repos[0].split("/")[-1] if repos else "your repository"

        if status == "COMPLETED":
            return f"Your cloud task for {repo_name} has completed and is verified on GitHub."
        elif status == "WAITING_FOR_APPROVAL":
            return f"Your approval is needed before making changes to {repo_name}."
        elif status == "FAILED":
            return f"The cloud task for {repo_name} could not be completed."
        else:
            return f"The cloud task for {repo_name} is currently {status.lower()}."

