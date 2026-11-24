"""Python Language Adapter for ALONE Programming Intelligence."""

import ast
from typing import Dict, Any, List, Optional
from .base_adapter import BaseLanguageAdapter


class PythonAdapter(BaseLanguageAdapter):
    def __init__(self):
        super().__init__("python", "Python")

    def validate_syntax(self, code: str) -> Dict[str, Any]:
        try:
            ast.parse(code)
            return {"valid": True, "errors": []}
        except SyntaxError as e:
            return {
                "valid": False,
                "errors": [
                    {
                        "line": e.lineno,
                        "offset": e.offset,
                        "message": str(e.msg),
                        "text": e.text
                    }
                ]
            }

    def get_test_command(self, test_path: Optional[str] = None) -> str:
        return f"pytest {test_path}" if test_path else "pytest -v"

    def get_build_command(self) -> str:
        return "python3 -m py_compile"

    def extract_dependencies(self, manifest_content: str) -> List[str]:
        deps = []
        for line in manifest_content.splitlines():
            line = line.strip()
            if line and not line.startswith("#"):
                clean = line.split("==")[0].split(">=")[0].split("<=")[0].strip()
                if clean:
                    deps.append(clean)
        return deps

    def format_code(self, code: str) -> str:
        return code.strip()

