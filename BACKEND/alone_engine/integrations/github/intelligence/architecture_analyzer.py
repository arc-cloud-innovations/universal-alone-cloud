from typing import Dict, Any, List
import re

class ArchitectureAnalyzer:
    """Analyzes codebase structure, design patterns, dependencies, and risks."""
    @staticmethod
    def inspect_structure(file_tree: List[Dict[str, Any]]) -> Dict[str, Any]:
        languages = set()
        frameworks = set()
        configs = []
        source_files = 0

        for node in file_tree:
            p = node["path"].lower()
            if p.endswith((".py", ".kt", ".swift", ".ts", ".js", ".go", ".rs", ".java")):
                source_files += 1
            if p.endswith(".py"): languages.add("Python")
            elif p.endswith(".kt"): languages.add("Kotlin")
            elif p.endswith(".swift"): languages.add("Swift")
            elif p.endswith((".ts", ".tsx")): languages.add("TypeScript")
            
            if "fastapi" in p or "app/main.py" in p: frameworks.add("FastAPI")
            if "dockerfile" in p: frameworks.add("Docker")
            if "k8s" in p: frameworks.add("Kubernetes")
            if "compose" in p: frameworks.add("Jetpack Compose")

            if any(p.endswith(c) for c in ["package.json", "requirements.txt", "pyproject.toml", "build.gradle.kts", "package.swift"]):
                configs.append(node["path"])

        return {
            "total_files": len(file_tree),
            "source_files": source_files,
            "detected_languages": sorted(list(languages)),
            "detected_frameworks": sorted(list(frameworks)),
            "manifest_files": configs,
            "complexity_rating": "HIGH" if source_files > 200 else ("MEDIUM" if source_files > 50 else "LOW")
        }
