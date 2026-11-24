"""Language Adapters Factory for ALONE Programming Intelligence."""

from typing import Optional
from .base_adapter import BaseLanguageAdapter
from .python_adapter import PythonAdapter
from .kotlin_adapter import KotlinAdapter
from .dart_adapter import DartAdapter
from .typescript_adapter import TypeScriptAdapter


ADAPTERS = {
    "python": PythonAdapter(),
    "kotlin": KotlinAdapter(),
    "dart": DartAdapter(),
    "typescript": TypeScriptAdapter(),
    "javascript": TypeScriptAdapter(),
}


def get_language_adapter(language_id: str) -> Optional[BaseLanguageAdapter]:
    return ADAPTERS.get(language_id.lower())

