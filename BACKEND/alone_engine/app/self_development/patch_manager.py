import difflib
from typing import Optional


class PatchManager:
    """Computes unified diffs to review and audit self-modifications."""

    @staticmethod
    def create_diff(original: str, modified: str, filename: str = "") -> str:
        orig_lines = original.splitlines(keepends=True)
        mod_lines = modified.splitlines(keepends=True)
        diff = difflib.unified_diff(orig_lines, mod_lines, fromfile=f"a/{filename}", tofile=f"b/{filename}")
        return "".join(diff)
