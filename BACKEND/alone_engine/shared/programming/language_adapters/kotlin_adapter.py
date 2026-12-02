"""Kotlin & Android Language Adapter for ALONE Programming Intelligence."""

import re
from typing import Dict, Any, List, Optional
from .base_adapter import BaseLanguageAdapter


class KotlinAdapter(BaseLanguageAdapter):
    def __init__(self):
        super().__init__("kotlin", "Kotlin")

    def validate_syntax(self, code: str) -> Dict[str, Any]:
        # Balanced bracket and basic keyword validation
        errors = []
        stack = []
        pairs = {')': '(', '}': '{', ']': '['}
        for idx, char in enumerate(code):
            if char in '({[':
                stack.append((char, idx))
            elif char in ')}]':
                if not stack or stack[-1][0] != pairs[char]:
                    errors.append({"line": code[:idx].count("\n") + 1, "message": f"Mismatched bracket '{char}'"})
                    break
                stack.pop()
        if stack:
            errors.append({"line": code[:stack[-1][1]].count("\n") + 1, "message": f"Unclosed bracket '{stack[-1][0]}'"})

        return {"valid": len(errors) == 0, "errors": errors}

    def get_test_command(self, test_path: Optional[str] = None) -> str:
        return f"./gradlew test --tests {test_path}" if test_path else "./gradlew test"

    def get_build_command(self) -> str:
        return "./gradlew assembleDebug"

    def extract_dependencies(self, manifest_content: str) -> List[str]:
        # Match implementation("group:artifact:version") or implementation 'group:artifact:version'
        matches = re.findall(r"""implementation[\s(]['"]([^'"]+)['"]""", manifest_content)
        return matches

    def format_code(self, code: str) -> str:
        return code.strip()

