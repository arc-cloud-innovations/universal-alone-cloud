"""Language Registry and Detection System for ALONE Programming Intelligence.
Supports 16 major programming languages and frameworks with automatic technology detection,
file extensions, test frameworks, and standard tooling.
"""

from typing import Dict, Any, List, Optional
import os
import re


LANGUAGE_DEFINITIONS: Dict[str, Dict[str, Any]] = {
    "python": {
        "name": "Python",
        "extensions": [".py", ".pyw", ".ipynb"],
        "category": "Backend / AI / Scripting",
        "manifests": ["pyproject.toml", "requirements.txt", "setup.py", "Pipfile"],
        "linters": ["ruff", "flake8", "pylint", "mypy"],
        "test_runners": ["pytest", "unittest"],
        "compilers": ["python3", "mypy"],
        "default_frameworks": ["FastAPI", "Django", "Flask", "PyTorch", "TensorFlow"]
    },
    "kotlin": {
        "name": "Kotlin",
        "extensions": [".kt", ".kts"],
        "category": "Mobile / Android / Backend",
        "manifests": ["build.gradle.kts", "build.gradle", "settings.gradle.kts"],
        "linters": ["ktlint", "detekt"],
        "test_runners": ["./gradlew test", "JUnit5"],
        "compilers": ["kotlinc", "gradle"],
        "default_frameworks": ["Jetpack Compose", "Android SDK", "Ktor", "Spring Boot"]
    },
    "java": {
        "name": "Java",
        "extensions": [".java"],
        "category": "Enterprise / Backend / Android",
        "manifests": ["pom.xml", "build.gradle", "settings.gradle"],
        "linters": ["checkstyle", "spotbugs"],
        "test_runners": ["mvn test", "./gradlew test", "JUnit5"],
        "compilers": ["javac", "maven", "gradle"],
        "default_frameworks": ["Spring Boot", "Quarkus", "Micronaut", "Android SDK"]
    },
    "typescript": {
        "name": "TypeScript",
        "extensions": [".ts", ".tsx"],
        "category": "Web / Frontend / Backend",
        "manifests": ["tsconfig.json", "package.json"],
        "linters": ["eslint", "tsc"],
        "test_runners": ["vitest", "jest", "playwright"],
        "compilers": ["tsc"],
        "default_frameworks": ["React", "Next.js", "Vue", "Angular", "Express", "NestJS"]
    },
    "javascript": {
        "name": "JavaScript",
        "extensions": [".js", ".jsx", ".mjs", ".cjs"],
        "category": "Web / Fullstack",
        "manifests": ["package.json"],
        "linters": ["eslint", "prettier"],
        "test_runners": ["jest", "vitest", "mocha"],
        "compilers": ["node"],
        "default_frameworks": ["React", "Node.js", "Express", "Next.js"]
    },
    "dart": {
        "name": "Dart",
        "extensions": [".dart"],
        "category": "Mobile / Cross-platform UI",
        "manifests": ["pubspec.yaml"],
        "linters": ["dart analyze", "flutter analyze"],
        "test_runners": ["flutter test", "dart test"],
        "compilers": ["dart", "flutter build"],
        "default_frameworks": ["Flutter"]
    },
    "swift": {
        "name": "Swift",
        "extensions": [".swift"],
        "category": "Mobile / Apple Platforms",
        "manifests": ["Package.swift", "Podfile", "*.xcodeproj"],
        "linters": ["swiftlint"],
        "test_runners": ["swift test", "xcodebuild test"],
        "compilers": ["swiftc", "xcodebuild"],
        "default_frameworks": ["SwiftUI", "UIKit", "Vapor"]
    },
    "go": {
        "name": "Go",
        "extensions": [".go"],
        "category": "Systems / Cloud Backend",
        "manifests": ["go.mod", "go.sum"],
        "linters": ["golangci-lint"],
        "test_runners": ["go test ./..."],
        "compilers": ["go build"],
        "default_frameworks": ["Gin", "Fiber", "Echo", "gRPC"]
    },
    "rust": {
        "name": "Rust",
        "extensions": [".rs"],
        "category": "Systems / High Performance",
        "manifests": ["Cargo.toml", "Cargo.lock"],
        "linters": ["cargo clippy"],
        "test_runners": ["cargo test"],
        "compilers": ["cargo build", "rustc"],
        "default_frameworks": ["Actix-web", "Axum", "Tokio"]
    },
    "cpp": {
        "name": "C++",
        "extensions": [".cpp", ".cc", ".cxx", ".hpp", ".h"],
        "category": "Systems / Native",
        "manifests": ["CMakeLists.txt", "Makefile"],
        "linters": ["clang-tidy", "cppcheck"],
        "test_runners": ["ctest", "gtest"],
        "compilers": ["g++", "clang++", "cmake"],
        "default_frameworks": ["Boost", "Qt", "Unreal Engine"]
    },
    "c": {
        "name": "C",
        "extensions": [".c", ".h"],
        "category": "Systems / Embedded",
        "manifests": ["Makefile", "CMakeLists.txt"],
        "linters": ["clang-tidy"],
        "test_runners": ["make test"],
        "compilers": ["gcc", "clang"],
        "default_frameworks": ["POSIX", "Linux Kernel", "FreeRTOS"]
    },
    "csharp": {
        "name": "C#",
        "extensions": [".cs"],
        "category": "Enterprise / Game Dev / Backend",
        "manifests": ["*.csproj", "*.sln"],
        "linters": ["dotnet format", "roslyn"],
        "test_runners": ["dotnet test"],
        "compilers": ["dotnet build", "csc"],
        "default_frameworks": [".NET Core", "ASP.NET", "Unity"]
    },
    "sql": {
        "name": "SQL",
        "extensions": [".sql"],
        "category": "Databases",
        "manifests": ["schema.sql", "migrations/"],
        "linters": ["sqlfluff"],
        "test_runners": ["pgTAP", "db-migrate"],
        "compilers": ["psql", "sqlite3"],
        "default_frameworks": ["PostgreSQL", "MySQL", "SQLite", "BigQuery"]
    },
    "html_css": {
        "name": "HTML/CSS",
        "extensions": [".html", ".css", ".scss", ".sass"],
        "category": "Web Markup / Styles",
        "manifests": ["tailwind.config.js", "package.json"],
        "linters": ["stylelint", "htmlhint"],
        "test_runners": [],
        "compilers": ["postcss", "sass"],
        "default_frameworks": ["Tailwind CSS", "Bootstrap", "Sass"]
    },
    "shell": {
        "name": "Shell / Bash",
        "extensions": [".sh", ".bash", ".zsh"],
        "category": "Automation / DevOps",
        "manifests": [],
        "linters": ["shellcheck"],
        "test_runners": ["bats"],
        "compilers": ["bash", "zsh"],
        "default_frameworks": ["POSIX Shell", "Bash", "Zsh"]
    }
}


class LanguageDetector:
    """Detects programming language and frameworks from text prompts, file extensions, or project files."""

    @staticmethod
    def detect_from_text(prompt: str) -> Dict[str, Any]:
        p_lower = prompt.lower()
        scores = {}
        for lang_key, meta in LANGUAGE_DEFINITIONS.items():
            score = 0
            # Match language name
            if re.search(rf"\b{re.escape(meta['name'].lower())}\b", p_lower):
                score += 5
            # Match key frameworks
            for fw in meta.get("default_frameworks", []):
                if re.search(rf"\b{re.escape(fw.lower())}\b", p_lower):
                    score += 4
            # Match key file extensions
            for ext in meta.get("extensions", []):
                if ext in p_lower:
                    score += 2
            # Match manifests
            for mf in meta.get("manifests", []):
                if mf.lower() in p_lower:
                    score += 3
            if score > 0:
                scores[lang_key] = score

        if scores:
            best_lang = max(scores, key=scores.get)
            meta = LANGUAGE_DEFINITIONS[best_lang]
            # Identify specific framework if mentioned
            detected_fw = None
            for fw in meta.get("default_frameworks", []):
                if re.search(rf"\b{re.escape(fw.lower())}\b", p_lower):
                    detected_fw = fw
                    break
            return {
                "language_id": best_lang,
                "language_name": meta["name"],
                "framework": detected_fw,
                "category": meta["category"],
                "confidence": min(1.0, 0.4 + (scores[best_lang] * 0.1)),
                "extensions": meta["extensions"],
                "test_runners": meta["test_runners"],
                "linters": meta["linters"]
            }

        # Default fallback if general code keyword without explicit language
        if any(w in p_lower for w in ["code", "function", "debug", "error", "api", "database", "sql"]):
            return {
                "language_id": "python",
                "language_name": "Python",
                "framework": "General",
                "category": "General Programming",
                "confidence": 0.5,
                "extensions": [".py"],
                "test_runners": ["pytest"],
                "linters": ["ruff"]
            }

        return {
            "language_id": "general",
            "language_name": "General",
            "framework": None,
            "category": "General Language",
            "confidence": 0.0,
            "extensions": [],
            "test_runners": [],
            "linters": []
        }

    @staticmethod
    def detect_from_path(file_path: str) -> Optional[Dict[str, Any]]:
        _, ext = os.path.splitext(file_path)
        ext = ext.lower()
        for lang_key, meta in LANGUAGE_DEFINITIONS.items():
            if ext in meta["extensions"]:
                return {
                    "language_id": lang_key,
                    "language_name": meta["name"],
                    "category": meta["category"],
                    "test_runners": meta["test_runners"],
                    "linters": meta["linters"]
                }
        return None

