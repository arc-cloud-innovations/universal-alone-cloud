"""TypeScript & JavaScript Language Adapter for ALONE Programming Intelligence."""

from typing import Dict, Any, List, Optional
import json
from .base_adapter import BaseLanguageAdapter


class TypeScriptAdapter(BaseLanguageAdapter):
    def __init__(self):
        super().__init__("typescript", "TypeScript")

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
        return f"npm test -- {test_path}" if test_path else "npm test"

    def get_build_command(self) -> str:
        return "npx tsc --noEmit"

    def extract_dependencies(self, manifest_content: str) -> List[str]:
        try:
            data = json.loads(manifest_content)
            deps = list(data.get("dependencies", {}).keys()) + list(data.get("devDependencies", {}).keys())
            return deps
        except Exception:
            return []

    def format_code(self, code: str) -> str:
        return code.strip()

