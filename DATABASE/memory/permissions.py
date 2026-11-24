"""Stone 3.0 Memory Permissions and Multi-Tenant Isolation Guard.

Section 40:
Enforces strict multi-user isolation (user A cannot access user B memories)
and cross-project access checks.
"""

from __future__ import annotations
from typing import Optional
from .models import Memory


class MemoryPermissionError(Exception):
    """Raised when memory access violates user or project isolation boundaries."""
    pass


class MemoryPermissionGuard:
    """Enforces multi-user boundaries and prevents cross-user leaks."""

    @staticmethod
    def verify_user_access(memory: Memory, requesting_user_id: str) -> None:
        """Verify that the requesting user owns the memory."""
        if not requesting_user_id or memory.user_id != requesting_user_id:
            raise MemoryPermissionError(
                f"Unauthorized memory access: memory {memory.id} owned by '{memory.user_id}', "
                f"requested by '{requesting_user_id}'"
            )

    @staticmethod
    def verify_project_scope(memory: Memory, active_project_id: Optional[str]) -> bool:
        """Check if memory matches active project scope if specified."""
        if not active_project_id:
            return True
        if memory.project_id is None:
            # Global user-level memory (e.g. communication preference)
            return True
        return memory.project_id == active_project_id
