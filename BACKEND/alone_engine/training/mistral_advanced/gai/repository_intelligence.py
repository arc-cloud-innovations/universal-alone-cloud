"""Capability 1 & Stage 3: Repository Intelligence Engine.
Analyzes ASTs, imports, frameworks, entry points, and dependencies across
Python, Kotlin, Swift, Dart, TypeScript/JavaScript, and Rust projects.
"""

import ast
import re
from typing import Dict, Any, List, Set
from .config import GAILanguage

class RepositoryIntelligenceEngine:
    """Understands multi-language project architectures, ASTs, and dependencies."""

    @classmethod
    def parse_python_ast(cls, source_code: str) -> Dict[str, Any]:
        """Extracts classes, functions, and import dependencies via Python AST."""
        try:
            tree = ast.parse(source_code)
            imports = []
            functions = []
            classes = []
            for node in ast.walk(tree):
                if isinstance(node, ast.Import):
                    for alias in node.names:
                        imports.append(alias.name)
                elif isinstance(node, ast.ImportFrom):
                    module = node.module or ""
                    for alias in node.names:
                        imports.append(f"{module}.{alias.name}")
                elif isinstance(node, ast.FunctionDef) or isinstance(node, ast.AsyncFunctionDef):
                    functions.append(node.name)
                elif isinstance(node, ast.ClassDef):
                    classes.append(node.name)
            return {
                "classes": classes,
                "functions": functions,
                "imports": imports,
                "syntax_valid": True
            }
        except SyntaxError as e:
            return {
                "classes": [],
                "functions": [],
                "imports": [],
                "syntax_valid": False,
                "error": str(e)
            }

    @classmethod
    def analyze_file_symbols(cls, filename: str, content: str) -> Dict[str, Any]:
        """Language-agnostic regex/AST symbol and dependency extraction."""
        ext = filename.split(".")[-1].lower() if "." in filename else ""
        if ext == "py":
            res = cls.parse_python_ast(content)
            res["language"] = GAILanguage.PYTHON.value
            return res
        
        # Regex extraction for Kotlin/Swift/Dart/TypeScript/Rust
        classes = []
        functions = []
        imports = []

        if ext in ["kt", "kts"]:
            lang = GAILanguage.KOTLIN.value
            classes = re.findall(r"(?:class|interface|object)\s+([A-Z][a-zA-Z0-9_]*)", content)
            functions = re.findall(r"fun\s+(?:<[^>]+>\s+)?([a-zA-Z0-9_]+)\s*\(", content)
            imports = re.findall(r"import\s+([a-zA-Z0-9_.*]+)", content)
        elif ext == "swift":
            lang = GAILanguage.SWIFT.value
            classes = re.findall(r"(?:class|struct|protocol|enum)\s+([A-Z][a-zA-Z0-9_]*)", content)
            functions = re.findall(r"func\s+([a-zA-Z0-9_]+)\s*\(", content)
            imports = re.findall(r"import\s+([a-zA-Z0-9_]+)", content)
        elif ext == "dart":
            lang = GAILanguage.DART.value
            classes = re.findall(r"class\s+([A-Z][a-zA-Z0-9_]*)", content)
            functions = re.findall(r"(?:void|[A-Za-z0-9_<>]+)\s+([a-zA-Z0-9_]+)\s*\([^)]*\)\s*(?:async\s*)?\{", content)
            imports = re.findall(r"import\s+['\"]([^'\"]+)['\"]", content)
        elif ext in ["ts", "tsx", "js", "jsx"]:
            lang = GAILanguage.TYPESCRIPT.value if "ts" in ext else GAILanguage.JAVASCRIPT.value
            classes = re.findall(r"(?:class|interface|type)\s+([A-Z][a-zA-Z0-9_]*)", content)
            functions = re.findall(r"(?:function\s+([a-zA-Z0-9_]+)|const\s+([a-zA-Z0-9_]+)\s*=\s*(?:async\s*)?\()", content)
            functions = [f[0] or f[1] for f in functions if f[0] or f[1]]
            imports = re.findall(r"import\s+.*?from\s+['\"]([^'\"]+)['\"]", content)
        elif ext == "rs":
            lang = GAILanguage.RUST.value
            classes = re.findall(r"(?:struct|enum|trait)\s+([A-Z][a-zA-Z0-9_]*)", content)
            functions = re.findall(r"fn\s+([a-zA-Z0-9_]+)\s*\(", content)
            imports = re.findall(r"use\s+([a-zA-Z0-9_:]+);", content)
        else:
            lang = "Unknown"

        return {
            "language": lang,
            "classes": classes,
            "functions": functions,
            "imports": imports,
            "syntax_valid": True
        }

    @classmethod
    def index_repository_structure(cls, files: List[str]) -> Dict[str, Any]:
        """Detects project framework, build system, entry points, and architectural patterns."""
        languages = set()
        frameworks = set()
        build_systems = set()
        entry_points = []

        file_set = set(files)

        # Build systems & frameworks
        if "pubspec.yaml" in file_set:
            languages.add(GAILanguage.DART.value)
            frameworks.add("Flutter")
            build_systems.add("Flutter / Dart")
            entry_points.append("lib/main.dart")

        if any(f.endswith(".gradle") or f.endswith(".gradle.kts") for f in files):
            languages.add(GAILanguage.KOTLIN.value)
            build_systems.add("Gradle")
            if any("Compose" in f or "MainActivity" in f for f in files):
                frameworks.add("Jetpack Compose / Android")

        if "Package.swift" in file_set or any(f.endswith(".xcodeproj") for f in files):
            languages.add(GAILanguage.SWIFT.value)
            frameworks.add("SwiftUI / Apple")
            build_systems.add("Swift Package Manager / Xcode")

        if "package.json" in file_set:
            languages.add(GAILanguage.TYPESCRIPT.value)
            build_systems.add("Node.js / npm")
            if any("next" in f for f in files):
                frameworks.add("Next.js")
            else:
                frameworks.add("React / Node")

        if "Cargo.toml" in file_set:
            languages.add(GAILanguage.RUST.value)
            build_systems.add("Cargo")
            entry_points.append("src/main.rs")

        if any(f in file_set for f in ["requirements.txt", "pyproject.toml", "setup.py"]):
            languages.add(GAILanguage.PYTHON.value)
            build_systems.add("Python pip / Poetry")
            if any("main.py" in f or "index.py" in f or "fastapi" in f for f in files):
                frameworks.add("FastAPI")
                entry_points.append("api/index.py" if "api/index.py" in file_set else "main.py")

        return {
            "total_files": len(files),
            "detected_languages": sorted(list(languages)),
            "detected_frameworks": sorted(list(frameworks)),
            "build_systems": sorted(list(build_systems)),
            "entry_points": entry_points,
            "architecture_pattern": "Modular Service Architecture" if len(files) > 20 else "Single Module"
        }

