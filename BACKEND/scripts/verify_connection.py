#!/usr/bin/env python3
"""
ALONE Architecture & Bidirectional Connection Verification Script
Tests and validates:
1. SQLite Database integrity and connectivity in ALONE/database/alone.db
2. Backend FastAPI endpoints (/health, /api/status, /command)
3. Frontend paths and symlinks (ALONE/frontend/android, ALONE/backend, ALONE/database)
"""

import sys
import os
import sqlite3
import json

def check_mark(success: bool) -> str:
    return "✅ OK" if success else "❌ FAILED"

def test_database():
    print("\n--- 1. Testing Database Connectivity (ALONE/database/alone.db) ---")
    script_dir = os.path.dirname(os.path.abspath(__file__))
    alone_dir = os.path.abspath(os.path.join(script_dir, ".."))
    db_path = os.path.join(alone_dir, "database", "alone.db")

    if not os.path.exists(db_path):
        print(f"Database file not found at: {db_path} {check_mark(False)}")
        return False

    try:
        conn = sqlite3.connect(db_path)
        cur = conn.cursor()
        cur.execute("SELECT name FROM sqlite_master WHERE type='table';")
        tables = [row[0] for row in cur.fetchall()]
        print(f"Found {len(tables)} tables: {', '.join(tables)}")

        # Check critical tables
        required_tables = ["sessions", "commands", "messages", "actions", "memory"]
        missing = [t for t in required_tables if t not in tables]
        if missing:
            print(f"Missing required tables: {missing} {check_mark(False)}")
            conn.close()
            return False

        # Test insert / select in sessions
        test_session_id = "test_conn_session"
        cur.execute("""
            INSERT INTO sessions (session_id, created_at, last_activity, turn_count, status)
            VALUES (?, ?, ?, ?, ?)
            ON CONFLICT(session_id) DO UPDATE SET last_activity=excluded.last_activity
        """, (test_session_id, 1000.0, 1000.0, 1, "test"))
        conn.commit()

        cur.execute("SELECT session_id, status FROM sessions WHERE session_id = ?", (test_session_id,))
        row = cur.fetchone()
        conn.close()

        success = row is not None and row[0] == test_session_id
        print(f"Database Read/Write Verification: {check_mark(success)}")
        return success
    except Exception as e:
        print(f"Database Exception: {e} {check_mark(False)}")
        return False

def test_backend_fastapi():
    print("\n--- 2. Testing Backend FastAPI Engine (ALONE/backend/alone_engine) ---")
    script_dir = os.path.dirname(os.path.abspath(__file__))
    engine_dir = os.path.abspath(os.path.join(script_dir, "..", "backend", "alone_engine"))

    if not os.path.exists(engine_dir):
        print(f"alone_engine directory not found at: {engine_dir} {check_mark(False)}")
        return False

    sys.path.insert(0, engine_dir)
    try:
        from fastapi.testclient import TestClient
        from server import app

        client = TestClient(app)

        # 1. Health endpoint
        res_health = client.get("/health")
        health_ok = res_health.status_code == 200 and res_health.json().get("status") == "healthy"
        print(f"GET /health: {res_health.status_code} {check_mark(health_ok)}")

        # 2. Status endpoint (includes database check)
        res_status = client.get("/api/status")
        status_json = res_status.json()
        status_ok = (
            res_status.status_code == 200 and
            status_json.get("status") == "online" and
            status_json.get("database") == "connected"
        )
        print(f"GET /api/status: {res_status.status_code} (Database: {status_json.get('database')}) {check_mark(status_ok)}")

        # 3. Command execution endpoint
        res_cmd = client.post("/command", json={"command": "status check"})
        cmd_ok = res_cmd.status_code == 200 and "response" in res_cmd.json()
        print(f"POST /command: {res_cmd.status_code} {check_mark(cmd_ok)}")

        return health_ok and status_ok and cmd_ok
    except Exception as e:
        print(f"Backend Exception: {e} {check_mark(False)}")
        return False

def test_frontend_structure():
    print("\n--- 3. Testing Frontend Project Structure ---")
    script_dir = os.path.dirname(os.path.abspath(__file__))
    alone_dir = os.path.abspath(os.path.join(script_dir, ".."))

    android_app_dir = os.path.join(alone_dir, "frontend", "android", "alone", "app")
    backend_client_file = os.path.join(
        android_app_dir, "src", "main", "java", "com", "alone", "backend", "AloneBackendClient.kt"
    )
    bridge_file = os.path.join(
        android_app_dir, "src", "main", "java", "com", "alone", "backend", "AloneBackendBridge.kt"
    )

    app_ok = os.path.exists(android_app_dir)
    client_ok = os.path.exists(backend_client_file)
    bridge_ok = os.path.exists(bridge_file)

    print(f"Android Project Directory: {check_mark(app_ok)}")
    print(f"AloneBackendClient.kt: {check_mark(client_ok)}")
    print(f"AloneBackendBridge.kt: {check_mark(bridge_ok)}")

    return app_ok and client_ok and bridge_ok

def main():
    print("==================================================")
    print("      ALONE ECOSYSTEM VERIFICATION SUITE          ")
    print("==================================================")

    db_ok = test_database()
    backend_ok = test_backend_fastapi()
    frontend_ok = test_frontend_structure()

    print("\n==================================================")
    all_passed = db_ok and backend_ok and frontend_ok
    if all_passed:
        print("🎉 ALL CHECKS PASSED: ALONE ECOSYSTEM FULLY CONNECTED & OPERATIONAL")
    else:
        print("⚠️ SOME CHECKS FAILED - REVIEW ABOVE LOGS")
    print("==================================================")
    sys.exit(0 if all_passed else 1)

if __name__ == "__main__":
    main()
