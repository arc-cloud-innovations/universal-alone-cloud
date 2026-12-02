"""Base Language Adapter for ALONE Programming Intelligence."""

from abc import ABC, abstractmethod
from typing import Dict, Any, List, Optional


class BaseLanguageAdapter(ABC):
    """Abstract base class for programming language adapters."""

    def __init__(self, language_id: str, language_name: str):
        self.language_id = language_id
        self.language_name = language_name

    @abstractmethod
    def validate_syntax(self, code: str) -> Dict[str, Any]:
        """Performs static syntax verification on raw code."""
        pass

    @abstractmethod
    def get_test_command(self, test_path: Optional[str] = None) -> str:
        """Returns the terminal CLI test execution command."""
        pass

    @abstractmethod
    def get_build_command(self) -> str:
        """Returns the build/compile CLI command."""
        pass

    @abstractmethod
    def extract_dependencies(self, manifest_content: str) -> List[str]:
        """Parses manifest file and extracts package dependencies."""
        pass

    @abstractmethod
    def format_code(self, code: str) -> str:
        """Applies formatting conventions."""
        pass

