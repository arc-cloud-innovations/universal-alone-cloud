"""Stone 3.0 Memory Extraction Engine.

Section 6 & 9:
Extracts candidate memories from user messages and conversation turns.
Distinguishes between explicit instructions ("Remember that..."), stable personal/project facts,
and temporary context.
"""

from __future__ import annotations
import re
from typing import List, Optional
from .models import CandidateMemory, MemoryCategory, MemorySource, MemoryType
from .classifier import MemoryClassifier
from .importance import MemoryImportanceScorer
from .privacy import MemoryPrivacyGuard


class MemoryExtractor:
    """Parses messages to extract prospective long-term memory candidates."""

    @staticmethod
    def extract_candidates(
        message: str,
        role: str = "user",
        conversation_id: Optional[str] = None,
        project_id: Optional[str] = None,
        source: str = MemorySource.CONVERSATION.value,
    ) -> List[CandidateMemory]:
        """Extract candidate memories from a message."""
        if role != "user" or not message or not message.strip():
            return []

        text = message.strip()
        candidates: List[CandidateMemory] = []

        # 1. Explicit Memory Commands (Section 9)
        # "Remember that I am building ALONE"
        # "Remember that Stone is the intelligence core of ALONE"
        # "Remember that I prefer short answers"
        # "Remember this: XYZ"
        explicit_match = re.search(
            r"(?i)\b(?:please\s+)?remember\s+(?:that|this(?::|\s+is|\s+that)?)\s+(.+)",
            text,
        )
        if explicit_match:
            statement = explicit_match.group(1).strip().rstrip(".?!")
            safe, reason = MemoryPrivacyGuard.check_memory_safety(statement, source)
            if safe:
                m_type, m_cat, conf = MemoryClassifier.classify(statement)
                sanitized = MemoryPrivacyGuard.sanitize_content(statement)
                importance = MemoryImportanceScorer.calculate_importance(
                    sanitized, m_cat, source=MemorySource.EXPLICIT_USER.value, is_explicit=True
                )
                candidates.append(
                    CandidateMemory(
                        content=sanitized,
                        type=m_type,
                        category=m_cat,
                        importance=importance,
                        confidence=1.0,
                        source=MemorySource.EXPLICIT_USER.value,
                        conversation_id=conversation_id,
                        project_id=project_id,
                    )
                )
            return candidates

        # 2. Strong User Preferences (Section 2, 7)
        # "I prefer implementation instructions as a single complete prompt"
        # "I prefer short answers"
        pref_match = re.search(
            r"(?i)\b(?:i\s+prefer|i\s+like|my\s+preference\s+is)\s+(.+)",
            text,
        )
        if pref_match:
            pref_content = f"User prefers {pref_match.group(1).strip().rstrip('.?!')}"
            safe, _ = MemoryPrivacyGuard.check_memory_safety(pref_content, source)
            if safe:
                m_type, m_cat, _ = MemoryClassifier.classify(pref_content)
                sanitized = MemoryPrivacyGuard.sanitize_content(pref_content)
                candidates.append(
                    CandidateMemory(
                        content=sanitized,
                        type=MemoryType.PREFERENCE.value,
                        category=m_cat,
                        importance=0.85,
                        confidence=0.95,
                        source=source,
                        conversation_id=conversation_id,
                        project_id=project_id,
                    )
                )

        # 3. Company & Identity Statements
        # "My company is called Universal Cloud Innovations Private Limited"
        company_match = re.search(
            r"(?i)\b(?:my\s+company\s+(?:is|is\s+called|name\s+is)|i\s+work\s+at)\s+([a-zA-Z0-9\s,\.]{3,60})",
            text,
        )
        if company_match:
            comp_name = company_match.group(1).strip().rstrip(".?!")
            comp_content = f"User company is {comp_name}"
            safe, _ = MemoryPrivacyGuard.check_memory_safety(comp_content, source)
            if safe:
                sanitized = MemoryPrivacyGuard.sanitize_content(comp_content)
                candidates.append(
                    CandidateMemory(
                        content=sanitized,
                        type=MemoryType.SEMANTIC.value,
                        category=MemoryCategory.COMPANY.value,
                        importance=0.90,
                        confidence=0.95,
                        source=source,
                        conversation_id=conversation_id,
                        project_id=project_id,
                    )
                )

        # 4. Building / Project Statements
        # "I am building ALONE"
        # "I'm building ALONE"
        build_match = re.search(
            r"(?i)\b(?:i\s+am|i'm)\s+building\s+([a-zA-Z0-9_\-\s]{2,30})",
            text,
        )
        if build_match:
            proj_name = build_match.group(1).strip().rstrip(".?!")
            proj_content = f"User is building {proj_name}"
            safe, _ = MemoryPrivacyGuard.check_memory_safety(proj_content, source)
            if safe:
                sanitized = MemoryPrivacyGuard.sanitize_content(proj_content)
                candidates.append(
                    CandidateMemory(
                        content=sanitized,
                        type=MemoryType.PROJECT.value,
                        category=MemoryCategory.PROJECT.value,
                        importance=0.90,
                        confidence=0.95,
                        source=source,
                        conversation_id=conversation_id,
                        project_id=project_id or proj_name.lower(),
                    )
                )

        return candidates
