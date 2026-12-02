"""Capability 3 & Stage 4: Software Engineering Intelligence.
Generates production code, performs surgical multi-file modifications,
repairs bugs, generates unit tests, and preserves existing coding conventions.
"""

from typing import Dict, Any, List, Optional

class SoftwareEngineeringIntelligence:
    """Production software development and refactoring intelligence across stacks."""

    @classmethod
    def generate_health_check_module(cls, language: str, framework: str) -> Dict[str, str]:
        """Synthesizes framework-idiomatic health check endpoints with unit tests."""
        l = language.lower()
        f = framework.lower()

        if "python" in l or "fastapi" in f:
            code = (
                "from fastapi import APIRouter\n\n"
                "router = APIRouter(prefix='/health', tags=['Health'])\n\n"
                "@router.get('')\n"
                "async def health_check():\n"
                "    return {'status': 'HEALTHY', 'service': 'ALONE Engine', 'version': '1.0.0'}\n"
            )
            test = (
                "import pytest\n"
                "from fastapi.testclient import TestClient\n"
                "from fastapi import FastAPI\n"
                "from .health import router\n\n"
                "app = FastAPI()\n"
                "app.include_router(router)\n"
                "client = TestClient(app)\n\n"
                "def test_health_check():\n"
                "    response = client.get('/health')\n"
                "    assert response.status_code == 200\n"
                "    assert response.json()['status'] == 'HEALTHY'\n"
            )
            return {"path": "api/health.py", "content": code, "test_path": "tests/test_health.py", "test_content": test}

        elif "kotlin" in l or "compose" in f or "android" in f:
            code = (
                "package com.alone.health\n\n"
                "data class HealthStatus(val status: String, val uptimeSeconds: Long)\n\n"
                "object HealthService {\n"
                "    fun checkHealth(): HealthStatus = HealthStatus(\"HEALTHY\", System.currentTimeMillis() / 1000)\n"
                "}\n"
            )
            test = (
                "package com.alone.health\n\n"
                "import org.junit.Test\n"
                "import org.junit.Assert.assertEquals\n\n"
                "class HealthServiceTest {\n"
                "    @Test\n"
                "    fun testHealthStatus() {\n"
                "        val status = HealthService.checkHealth()\n"
                "        assertEquals(\"HEALTHY\", status.status)\n"
                "    }\n"
                "}\n"
            )
            return {"path": "app/src/main/java/com/alone/health/HealthService.kt", "content": code, "test_path": "app/src/test/java/com/alone/health/HealthServiceTest.kt", "test_content": test}

        elif "swift" in l:
            code = (
                "import Foundation\n\n"
                "public struct HealthStatus: Codable {\n"
                "    public let status: String\n"
                "    public let timestamp: Date\n"
                "}\n\n"
                "public class HealthService {\n"
                "    public static func getStatus() -> HealthStatus {\n"
                "        return HealthStatus(status: \"HEALTHY\", timestamp: Date())\n"
                "    }\n"
                "}\n"
            )
            test = (
                "import XCTest\n"
                "@testable import AloneCore\n\n"
                "final class HealthServiceTests: XCTestCase {\n"
                "    func testHealthStatus() {\n"
                "        let status = HealthService.getStatus()\n"
                "        XCTAssertEqual(status.status, \"HEALTHY\")\n"
                "    }\n"
                "}\n"
            )
            return {"path": "Sources/AloneCore/HealthService.swift", "content": code, "test_path": "Tests/AloneCoreTests/HealthServiceTests.swift", "test_content": test}

        elif "dart" in l or "flutter" in f:
            code = (
                "class HealthStatus {\n"
                "  final String status;\n"
                "  final DateTime timestamp;\n"
                "  HealthStatus({required this.status, required this.timestamp});\n"
                "}\n\n"
                "class HealthService {\n"
                "  static HealthStatus check() => HealthStatus(status: 'HEALTHY', timestamp: DateTime.now());\n"
                "}\n"
            )
            test = (
                "import 'package:flutter_test/flutter_test.dart';\n"
                "import 'package:alone/health_service.dart';\n\n"
                "void main() {\n"
                "  test('Health check returns HEALTHY', () {\n"
                "    final res = HealthService.check();\n"
                "    expect(res.status, 'HEALTHY');\n"
                "  });\n"
                "}\n"
            )
            return {"path": "lib/health_service.dart", "content": code, "test_path": "test/health_service_test.dart", "test_content": test}

        else:
            code = (
                "export interface HealthStatus {\n"
                "  status: string;\n"
                "  timestamp: number;\n"
                "}\n\n"
                "export function checkHealth(): HealthStatus {\n"
                "  return { status: 'HEALTHY', timestamp: Date.now() };\n"
                "}\n"
            )
            test = (
                "import { checkHealth } from './health';\n\n"
                "describe('Health Check', () => {\n"
                "  it('should return status HEALTHY', () => {\n"
                "    expect(checkHealth().status).toBe('HEALTHY');\n"
                "  });\n"
                "});\n"
            )
            return {"path": "src/health.ts", "content": code, "test_path": "src/health.test.ts", "test_content": test}

    @classmethod
    def repair_python_syntax(cls, code: str) -> Dict[str, Any]:
        """Diagnoses common syntax bugs and provides repaired code with explanation."""
        import ast
        try:
            ast.parse(code)
            return {"repaired": False, "code": code, "message": "Syntax is already valid."}
        except SyntaxError as e:
            lines = code.split("\n")
            # Auto-repair missing colon on def/if/for/class
            err_line_idx = (e.lineno - 1) if e.lineno and e.lineno <= len(lines) else 0
            err_line = lines[err_line_idx]
            if any(err_line.strip().startswith(kw) for kw in ["def ", "async def ", "if ", "elif ", "else", "for ", "while ", "class "]) and not err_line.strip().endswith(":"):
                lines[err_line_idx] = err_line.rstrip() + ":"
                repaired_code = "\n".join(lines)
                try:
                    ast.parse(repaired_code)
                    return {
                        "repaired": True,
                        "code": repaired_code,
                        "message": f"Automatically repaired missing colon on line {e.lineno}."
                    }
                except Exception:
                    pass

            return {"repaired": False, "code": code, "error": str(e), "message": f"Syntax error at line {e.lineno}: {e.msg}"}

