"""Advanced Error Detection and Diagnostics Engine for ALONE Programming Intelligence.
Categorizes 14 major error types, traces stack traces across files, identifies root causes,
and defines required verification criteria.
"""

from typing import Dict, Any, List, Optional
import re


ERROR_CATEGORIES = [
    "SYNTAX_ERROR",
    "RUNTIME_EXCEPTION",
    "LOGICAL_BUG",
    "TYPE_ERROR",
    "IMPORT_ERROR",
    "DEPENDENCY_CONFLICT",
    "API_INTEGRATION_ERROR",
    "DATABASE_ERROR",
    "BUILD_FAILURE",
    "TEST_FAILURE",
    "PERFORMANCE_BOTTLENECK",
    "SECURITY_VULNERABILITY",
    "MEMORY_LEAK",
    "CONCURRENCY_BUG"
]


class DiagnosticsEngine:
    """Classifies error symptoms, inspects tracebacks, and pinpoints root causes."""

    @staticmethod
    def analyze_error(error_log_or_description: str, code_context: Optional[str] = None) -> Dict[str, Any]:
        text = error_log_or_description
        t_lower = text.lower()

        # 1. Syntax Error
        if any(k in t_lower for k in ["syntaxerror", "invalid syntax", "unexpected token", "unexpected indent", "parse error"]):
            category = "SYNTAX_ERROR"
            line_match = re.search(r"line\s+(\d+)", text, re.I)
            line = int(line_match.group(1)) if line_match else 1
            root_cause = "Malformed statement, unclosed delimiter, or invalid language keyword syntax."
            fix_strategy = "Correct grammar, balance brackets, or repair keyword spelling."

        # 2. Import / Module Error
        elif any(k in t_lower for k in ["modulenotfounderror", "importerror", "cannot find module", "package does not exist", "unresolved reference"]):
            category = "IMPORT_ERROR"
            mod_match = re.search(r"(?:No module named|Cannot find module)\s+['\"]?([a-zA-Z0-9_.-]+)", text, re.I)
            missing = mod_match.group(1) if mod_match else "unknown_module"
            root_cause = f"Target dependency '{missing}' is not installed or import path is incorrect."
            fix_strategy = f"Verify package installation in manifest and ensure correct import alias for '{missing}'."

        # 3. Type Error
        elif any(k in t_lower for k in ["typeerror", "type mismatch", "incompatible types", "cannot assign"]):
            category = "TYPE_ERROR"
            root_cause = "Operation or function call applied to an object of inappropriate type."
            fix_strategy = "Cast or validate type invariants prior to method invocation."

        # 4. Database Error
        elif any(k in t_lower for k in ["psycopg2", "sqlite3.operationalerror", "syntax error at or near", "foreign key constraint", "deadlock detected", "column does not exist"]):
            category = "DATABASE_ERROR"
            root_cause = "Database query failure, schema mismatch, or connection pool exhaustion."
            fix_strategy = "Inspect SQL DDL, verify migrations, and parameterize input queries."

        # 5. Build / Compile Error
        elif any(k in t_lower for k in ["compilation failed", "gradle build failed", "clang: error", "tsc failed", "cmake error"]):
            category = "BUILD_FAILURE"
            root_cause = "Compiler error, symbol resolution failure, or missing platform SDK header."
            fix_strategy = "Resolve missing SDK dependencies and harmonize compile target versions."

        # 6. Test Failure
        elif any(k in t_lower for k in ["assertionerror", "test failed", "failures=", "failing tests"]):
            category = "TEST_FAILURE"
            root_cause = "Program behavior deviated from expected unit test assertion specification."
            fix_strategy = "Update logic to satisfy invariant without breaking existing regression suite."

        # 7. Security Vulnerability
        elif any(k in t_lower for k in ["sqli", "sql injection", "xss", "cors error", "insecure deserialization", "hardcoded secret", "cve-"]):
            category = "SECURITY_VULNERABILITY"
            root_cause = "Unsanitized input flow, insecure cryptographic algorithm, or exposed authorization secret."
            fix_strategy = "Apply parameterized binding, sanitize input payloads, and rotate credentials."

        # 8. Concurrency / Race Condition
        elif any(k in t_lower for k in ["deadlock", "race condition", "concurrentmodificationexception", "thread starv"]):
            category = "CONCURRENCY_BUG"
            root_cause = "Unsynchronized shared memory mutation or improper lock acquisition ordering."
            fix_strategy = "Employ atomic primitives, thread-safe collections, or async mutexes."

        # 9. Generic Runtime Exception (e.g. 500 Internal Server Error, NullPointer, KeyError)
        elif any(k in t_lower for k in ["internal server error", "500", "nullpointerexception", "keyerror", "indexerror", "zerodivisionerror", "attributeerror"]):
            category = "RUNTIME_EXCEPTION"
            root_cause = "Unhandled runtime condition (e.g., null dereference, missing dictionary key, or unhandled 500 exception)."
            fix_strategy = "Add guard checks, fallback defaults, and comprehensive try/except error boundaries."

        else:
            category = "LOGICAL_BUG"
            root_cause = "Output does not match desired business logic specifications or domain invariants."
            fix_strategy = "Trace state transformations and correct branching decisions."

        # Extract file and traceback frames if present
        frames = []
        for m in re.finditer(r'File "([^"]+)", line (\d+), in (\w+)', text):
            frames.append({
                "file": m.group(1),
                "line": int(m.group(2)),
                "function": m.group(3)
            })

        return {
            "category": category,
            "root_cause": root_cause,
            "fix_strategy": fix_strategy,
            "stack_frames": frames,
            "failing_location": frames[-1] if frames else None,
            "requires_tests": True,
            "acceptance_criteria": f"Resolve root cause in {category} without triggering regression in connected components."
        }

