"""
Structural AST Outline Tool for the ALONE Mistral Coding & Reasoning Agent.
Uses Python's native `ast` module for exact Python class/method/function outlines,
optional `tree_sitter` when installed, and multi-language structural patterns
for Kotlin, Java, TypeScript, JavaScript, Go, and Rust (Python 3.13/3.14 safe).
"""

from __future__ import annotations

import ast
import re

from langchain_core.tools import tool

from .tools import _resolve_safe_path

EXT_TO_LANGUAGE = {
    ".py": "python",
    ".kt": "kotlin",
    ".kts": "kotlin",
    ".java": "java",
    ".ts": "typescript",
    ".tsx": "typescript",
    ".js": "javascript",
    ".jsx": "javascript",
    ".go": "go",
    ".rs": "rust",
}


def _outline_python_ast(source: str) -> list[str]:
    """Extracts exact classes, methods, functions, and line ranges using Python's built-in AST."""
    tree = ast.parse(source)
    definitions: list[str] = []

    def visit(node: ast.AST, indent: int = 0) -> None:
        prefix = "  " * indent
        if isinstance(node, ast.ClassDef):
            end_ln = getattr(node, "end_lineno", node.lineno)
            bases = [ast.unparse(b) for b in node.bases] if node.bases else []
            sig = f"class {node.name}({', '.join(bases)})" if bases else f"class {node.name}"
            definitions.append(f"{prefix}Line {node.lineno}-{end_ln}: {sig}")
            for child in node.body:
                visit(child, indent + 1)
        elif isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef)):
            end_ln = getattr(node, "end_lineno", node.lineno)
            kind = "async def" if isinstance(node, ast.AsyncFunctionDef) else "def"
            args = [a.arg for a in node.args.args]
            definitions.append(f"{prefix}Line {node.lineno}-{end_ln}: {kind} {node.name}({', '.join(args)})")

    for top in tree.body:
        visit(top, 0)
    return definitions


def _outline_regex_structural(source: str, language: str) -> list[str]:
    """Multi-language structural symbol outline fallback for Kotlin, Java, TS/JS, Go, Rust."""
    patterns = {
        "kotlin": re.compile(
            r"^\s*(?:(?:public|private|internal|protected|open|abstract|sealed|data|enum|suspend|override|inline)\s+)*"
            r"(?:class|interface|object|fun)\s+[\w<>.,\s?:()=]+"
        ),
        "java": re.compile(
            r"^\s*(?:(?:public|private|protected|static|final|abstract)\s+)*"
            r"(?:class|interface|enum|record)\s+\w+"
        ),
        "typescript": re.compile(
            r"^\s*(?:export\s+)?(?:default\s+)?(?:async\s+)?"
            r"(?:function|class|interface|type)\s+\w+"
        ),
        "javascript": re.compile(
            r"^\s*(?:export\s+)?(?:default\s+)?(?:async\s+)?(?:function|class)\s+\w+"
        ),
        "go": re.compile(r"^\s*(?:func|type)\s+[\w*()\[\]\s]+"),
        "rust": re.compile(r"^\s*(?:pub\s+)?(?:async\s+)?(?:fn|struct|enum|trait|impl)\s+[\w<>:,\s]+"),
    }
    pat = patterns.get(language, patterns["typescript"])
    definitions: list[str] = []
    for lineno, line in enumerate(source.splitlines(), start=1):
        if pat.match(line):
            definitions.append(f"Line {lineno}: {line.strip()[:120]}")
    return definitions


@tool
def get_file_outline(file_path: str, language: str = "auto") -> str:
    """Extracts class, interface, and function definitions with line numbers from a source file."""
    try:
        resolved = _resolve_safe_path(file_path)
        if not resolved.is_file():
            return f"Error: File '{file_path}' does not exist."

        lang = language.lower().strip()
        if lang in ("auto", ""):
            lang = EXT_TO_LANGUAGE.get(resolved.suffix.lower(), "python")

        source = resolved.read_text(encoding="utf-8", errors="replace")

        if lang == "python":
            try:
                defs = _outline_python_ast(source)
                return "\n".join(defs) if defs else "No classes or functions found."
            except SyntaxError as syn_err:
                return f"Python AST SyntaxError at line {syn_err.lineno}: {syn_err.msg}"

        defs = _outline_regex_structural(source, lang)
        return "\n".join(defs) if defs else f"No symbols found for language '{lang}'."
    except (OSError, ValueError) as e:
        return f"AST Parse error: {e}"
