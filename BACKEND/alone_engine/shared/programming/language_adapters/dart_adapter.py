"""Dart & Flutter Language Adapter for ALONE Programming Intelligence."""

import re
from typing import Dict, Any, List, Optional
from .base_adapter import BaseLanguageAdapter


class DartAdapter(BaseLanguageAdapter):
    def __init__(self):
        super().__init__("dart", "Dart")

    def validate_syntax(self, code: str) -> Dict[str, Any]:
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
        return f"flutter test {test_path}" if test_path else "flutter test"

    def get_build_command(self) -> str:
        return "flutter analyze"

    def extract_dependencies(self, manifest_content: str) -> List[str]:
        # Parse pubspec.yaml dependencies
        deps = []
        in_deps = False
        for line in manifest_content.splitlines():
            if line.strip().startswith("dependencies:"):
                in_deps = True
                continue
            elif in_deps and line and not line.startswith(" ") and not line.startswith("\t"):
                in_deps = False
            elif in_deps and ":" in line:
                pkg = line.split(":")[0].strip()
                if pkg and not pkg.startswith("#"):
                    deps.append(pkg)
        return deps

    def format_code(self, code: str) -> str:
        return code.strip()

